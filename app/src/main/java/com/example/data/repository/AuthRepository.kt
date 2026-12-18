
package com.example.data.repository

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.GetCredentialInterruptedException
import androidx.credentials.exceptions.GetCredentialProviderConfigurationException
import androidx.credentials.exceptions.GetCredentialUnsupportedException
import androidx.credentials.exceptions.NoCredentialException
import androidx.room.withTransaction
import com.example.core.notifications.LocalAlertNotifier
import com.example.core.security.PinSecurity
import com.example.core.security.UnusualActivityDetector
import com.example.data.local.MamoDatabase
import com.example.data.local.dao.ExchangeRateDao
import com.example.data.local.dao.InventoryDao
import com.example.data.local.dao.SystemDao
import com.example.data.local.dao.UserDao
import com.example.data.local.entity.AuditLogEntity
import com.example.data.local.entity.CategoryEntity
import com.example.data.local.entity.ExchangeRateEntity
import com.example.data.local.entity.NotificationEntity
import com.example.data.local.entity.UserEntity
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.UserRole
import com.example.domain.model.WorkerPermissions
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.Firebase
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.auth
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

data class ActiveSession(
    val user: UserEntity,
    val role: UserRole,
    val permissions: WorkerPermissions
)

@Singleton
open class AuthRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: MamoDatabase,
    private val userDao: UserDao,
    private val inventoryDao: InventoryDao,
    private val exchangeRateDao: ExchangeRateDao,
    private val systemDao: SystemDao,
    private val localAlertNotifier: LocalAlertNotifier
) {
    constructor(
        context: Context,
        db: MamoDatabase,
        userDao: UserDao,
        inventoryDao: InventoryDao,
        exchangeRateDao: ExchangeRateDao,
        systemDao: SystemDao
    ) : this(
        context = context,
        db = db,
        userDao = userDao,
        inventoryDao = inventoryDao,
        exchangeRateDao = exchangeRateDao,
        systemDao = systemDao,
        localAlertNotifier = LocalAlertNotifier.noop()
    )

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val _activeSession = MutableStateFlow<ActiveSession?>(null)
    val activeSession: StateFlow<ActiveSession?> = _activeSession.asStateFlow()

    @Volatile
    private var consecutiveFailedPinAttempts: Int = 0

    val allUsers: Flow<List<UserEntity>> = userDao.observeAllUsers()
    val activeUsers: Flow<List<UserEntity>> = userDao.observeActiveUsers()

    suspend fun hasAdminAccount(): Boolean =
        userDao.countAdmins() > 0

    suspend fun getAdminUser(): UserEntity? =
        userDao.getAdminUser()

    open fun getCurrentFirebaseUser(): FirebaseUser? =
        runCatching { Firebase.auth.currentUser }.getOrNull()

    /**
     * One-time initial setup for the single Admin
     * + 4 base hardware categories.
     */
    suspend fun setupSingleAdmin(
        adminName: String,
        pin: String,
        initialExchangeRate: Double,
        biometricEnabled: Boolean,
        firebaseUser: FirebaseUser?
    ): Result<UserEntity> = runCatching {

        require(pin.length >= 4) {
            "رمز PIN يجب أن يكون 4 أرقام على الأقل"
        }

        require(initialExchangeRate.isFinite() && initialExchangeRate > 0.0) {
            "يرجى إدخال سعر صرف صحيح"
        }

        val existingAdmins = userDao.countAdmins()

        require(existingAdmins == 0) {
            "حساب المدير موجود مسبقاً ولا يمكن إنشاء مدير ثانٍ"
        }

        val salt = PinSecurity.generateSalt()
        val hash = PinSecurity.hashPin(pin, salt)
        val adminId = UUID.randomUUID().toString()
        val now = System.currentTimeMillis()

        val admin = UserEntity(
            id = adminId,
            name = adminName.ifBlank { "أحمد نوار المامو" },
            role = UserRole.ADMIN.name,
            pinHash = hash,
            pinSalt = salt,
            permissionsJson = json.encodeToString(
                WorkerPermissions.serializer(),
                WorkerPermissions.ADMIN_ALL
            ),
            firebaseUid = firebaseUser?.uid,
            firebaseEmail = firebaseUser?.email,
            biometricEnabled = biometricEnabled,
            isActive = true,
            createdAt = now,
            updatedAt = now,
            createdBy = adminId
        )

        val baseCategories = listOf(
            CategoryEntity(
                name = "أدوات صحية",
                iconKey = "plumbing",
                colorHex = "#0284C7",
                sortOrder = 1,
                createdBy = adminId
            ),
            CategoryEntity(
                name = "مواد بناء",
                iconKey = "construction",
                colorHex = "#EA580C",
                sortOrder = 2,
                createdBy = adminId
            ),
            CategoryEntity(
                name = "أدوات كهربائية",
                iconKey = "electrical",
                colorHex = "#D97706",
                sortOrder = 3,
                createdBy = adminId
            ),
            CategoryEntity(
                name = "خردوات صغيرة",
                iconKey = "hardware",
                colorHex = "#1C377E",
                sortOrder = 4,
                createdBy = adminId
            )
        )

        val initialRate = ExchangeRateEntity(
            dateKey = NumberFormatter.todayDateKey(now),
            usdToSypRate = initialExchangeRate,
            note = "سعر الصرف الافتتاحي",
            createdAt = now,
            updatedAt = now,
            createdBy = adminId
        )

        db.withTransaction {
            userDao.insertUser(admin)

            if (inventoryDao.getCategoriesOnce().isEmpty()) {
                inventoryDao.insertCategories(baseCategories)
            }

            exchangeRateDao.insertRate(initialRate)

            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = adminId,
                    userName = admin.name,
                    actionType = "ADMIN_INITIAL_SETUP",
                    entityType = "users",
                    entityId = adminId,
                    details = "تم تأسيس حساب المدير الوحيد وتصنيفات المتجر الأساسية",
                    createdBy = adminId
                )
            )
        }

        _activeSession.value = ActiveSession(
            user = admin,
            role = UserRole.ADMIN,
            permissions = WorkerPermissions.ADMIN_ALL
        )

        admin
    }

    suspend fun loginWithPin(
        userId: String,
        pin: String,
        onSecurityAlertCapture: (suspend () -> String?)? = null
    ): Result<ActiveSession> = runCatching {

        val user = userDao.getUserById(userId)
            ?: error("المستخدم غير موجود")

        require(user.isActive && !user.isDeleted) {
            "هذا الحساب موقوف حالياً"
        }

        val ok = PinSecurity.verifyPin(
            pin,
            user.pinSalt,
            user.pinHash
        )

        if (!ok) {
            consecutiveFailedPinAttempts++
            val isUnusual = consecutiveFailedPinAttempts >= UnusualActivityDetector.FAILED_PIN_ALERT_THRESHOLD
            val capturedPhotoPath = if (isUnusual) {
                runCatching { onSecurityAlertCapture?.invoke() }.getOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            val photoSuffix = if (capturedPhotoPath != null) " — تم التقاط صورة بالكاميرا الأمامية" else ""
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = user.id,
                    userName = user.name,
                    actionType = "FAILED_PIN_LOGIN",
                    entityType = "users",
                    entityId = user.id,
                    details = "محاولة دخول فاشلة برمز PIN للمستخدم: ${user.name} (محاولة #$consecutiveFailedPinAttempts)$photoSuffix",
                    severity = if (isUnusual) "CRITICAL" else "WARNING",
                    isUnusual = isUnusual,
                    createdBy = user.id,
                    attachmentPath = capturedPhotoPath
                )
            )
            if (isUnusual) {
                val title = "تنبيه أمني: محاولات PIN متكررة فاشلة"
                val message = "تم تسجيل $consecutiveFailedPinAttempts محاولات دخول فاشلة للحساب (${user.name})$photoSuffix."
                systemDao.insertNotification(
                    NotificationEntity(
                        title = title,
                        message = message,
                        type = "SECURITY_ALERT",
                        referenceId = user.id,
                        createdBy = user.id,
                        attachmentPath = capturedPhotoPath
                    )
                )
                localAlertNotifier.notifyUnusualActivity(title, message, isCritical = true)
            }
            error("رمز PIN غير صحيح")
        }
        consecutiveFailedPinAttempts = 0

        val role = if (user.role == UserRole.ADMIN.name) {
            UserRole.ADMIN
        } else {
            UserRole.WORKER
        }

        val perms = if (role == UserRole.ADMIN) {
            WorkerPermissions.ADMIN_ALL
        } else {
            runCatching {
                json.decodeFromString(
                    WorkerPermissions.serializer(),
                    user.permissionsJson
                )
            }.getOrDefault(WorkerPermissions.DEFAULT_WORKER)
        }

        val session = ActiveSession(
            user = user,
            role = role,
            permissions = perms
        )

        _activeSession.value = session

        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = user.id,
                userName = user.name,
                actionType = "USER_LOGIN",
                entityType = "users",
                entityId = user.id,
                details = "تسجيل دخول محلي عبر رمز PIN",
                createdBy = user.id
            )
        )

        session
    }

    suspend fun unlockAdminWithBiometric(): Result<ActiveSession> =
        runCatching {

            val admin = userDao.getAdminUser()
                ?: error("حساب المدير غير مهيأ")

            require(admin.biometricEnabled) {
                "البصمة غير مفعلة لحساب المدير"
            }

            val session = ActiveSession(
                user = admin,
                role = UserRole.ADMIN,
                permissions = WorkerPermissions.ADMIN_ALL
            )

            _activeSession.value = session

            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = admin.id,
                    userName = admin.name,
                    actionType = "BIOMETRIC_LOGIN",
                    entityType = "users",
                    entityId = admin.id,
                    details = "فتح التطبيق عبر بصمة المدير",
                    createdBy = admin.id
                )
            )

            session
        }

    fun lockSession() {
        _activeSession.value = null
    }

    // Admin-only worker management
    // Workers can never be promoted to ADMIN.

    suspend fun createWorker(
        name: String,
        pin: String,
        permissions: WorkerPermissions
    ): Result<UserEntity> = runCatching {

        val current = _activeSession.value
            ?: error("يجب تسجيل الدخول أولاً")

        require(current.role == UserRole.ADMIN) {
            "صلاحية إنشاء العمال محصورة بالمدير فقط"
        }

        require(name.isNotBlank()) {
            "يرجى إدخال اسم العامل"
        }

        require(pin.length >= 4) {
            "رمز PIN يجب أن يكون 4 أرقام على الأقل"
        }

        val salt = PinSecurity.generateSalt()
        val hash = PinSecurity.hashPin(pin, salt)

        val worker = UserEntity(
            name = name.trim(),
            role = UserRole.WORKER.name,
            pinHash = hash,
            pinSalt = salt,
            permissionsJson = json.encodeToString(
                WorkerPermissions.serializer(),
                permissions
            ),
            isActive = true,
            createdBy = current.user.id
        )

        userDao.insertUser(worker)

        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = current.user.id,
                userName = current.user.name,
                actionType = "CREATE_WORKER",
                entityType = "users",
                entityId = worker.id,
                details = "إضافة عامل جديد: ${worker.name}",
                createdBy = current.user.id
            )
        )

        worker
    }

    suspend fun updateWorkerPermissions(
        workerId: String,
        permissions: WorkerPermissions,
        newPin: String? = null
    ): Result<Unit> = runCatching {

        val current = _activeSession.value
            ?: error("يجب تسجيل الدخول")

        require(current.role == UserRole.ADMIN) {
            "تعديل الصلاحيات محصور بالمدير فقط"
        }

        val target = userDao.getUserById(workerId)
            ?: error("العامل غير موجود")

        require(target.role != UserRole.ADMIN.name) {
            "لا يمكن تعديل دور المدير من هذه الشاشة"
        }

        val (salt, hash) = if (!newPin.isNullOrBlank()) {
            require(newPin.length >= 4) {
                "رمز PIN يجب أن يكون 4 أرقام على الأقل"
            }

            val s = PinSecurity.generateSalt()
            s to PinSecurity.hashPin(newPin, s)
        } else {
            target.pinSalt to target.pinHash
        }

        val oldPerms = runCatching {
            json.decodeFromString(WorkerPermissions.serializer(), target.permissionsJson)
        }.getOrDefault(WorkerPermissions.DEFAULT_WORKER)

        val updated = target.copy(
            role = UserRole.WORKER.name,
            pinSalt = salt,
            pinHash = hash,
            permissionsJson = json.encodeToString(
                WorkerPermissions.serializer(),
                permissions
            ),
            updatedAt = System.currentTimeMillis()
        )

        userDao.updateUser(updated)

        val oldSummary = formatPermissionsSummary(oldPerms)
        val newSummary = formatPermissionsSummary(permissions) + if (!newPin.isNullOrBlank()) " + تغيير PIN" else ""
        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = current.user.id,
                userName = current.user.name,
                actionType = "UPDATE_WORKER_PERMISSIONS",
                entityType = "users",
                entityId = workerId,
                details = "تحديث صلاحيات العامل: ${target.name}",
                oldValue = oldSummary,
                newValue = newSummary,
                severity = "WARNING",
                createdBy = current.user.id
            )
        )
    }

    /**
     * Verifies the single store Admin PIN for sensitive operations, financial reports,
     * and Settings protection — never modifies session role or allows worker elevation.
     */
    suspend fun verifyAdminPin(
        pin: String,
        actionLabel: String,
        onSecurityAlertCapture: (suspend () -> String?)? = null
    ): Result<Boolean> = runCatching {
        val admin = userDao.getAdminUser()
            ?: error("حساب المدير غير مهيأ")
        val current = _activeSession.value
        val actorId = current?.user?.id ?: admin.id
        val actorName = current?.user?.name ?: admin.name

        val ok = PinSecurity.verifyPin(pin, admin.pinSalt, admin.pinHash)
        if (ok) {
            consecutiveFailedPinAttempts = 0
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = actorId,
                    userName = actorName,
                    actionType = "ADMIN_PIN_AUTHORIZED",
                    entityType = "security",
                    entityId = admin.id,
                    details = "تفويض رمز PIN المدير لعملية: $actionLabel",
                    severity = "INFO",
                    isUnusual = false,
                    createdBy = actorId
                )
            )
            true
        } else {
            consecutiveFailedPinAttempts++
            val unusual = consecutiveFailedPinAttempts >= UnusualActivityDetector.FAILED_PIN_ALERT_THRESHOLD
            val capturedPhotoPath = if (unusual) {
                runCatching { onSecurityAlertCapture?.invoke() }.getOrNull()?.takeIf { it.isNotBlank() }
            } else {
                null
            }
            val photoSuffix = if (capturedPhotoPath != null) " — تم التقاط صورة بالكاميرا الأمامية" else ""
            systemDao.insertAuditLog(
                AuditLogEntity(
                    userId = actorId,
                    userName = actorName,
                    actionType = "FAILED_ADMIN_PIN",
                    entityType = "security",
                    entityId = admin.id,
                    details = "فشل التحقق من رمز PIN المدير لعملية: $actionLabel (محاولة #$consecutiveFailedPinAttempts)$photoSuffix",
                    severity = if (unusual) "CRITICAL" else "WARNING",
                    isUnusual = unusual,
                    createdBy = actorId,
                    attachmentPath = capturedPhotoPath
                )
            )
            if (unusual) {
                val title = "تنبيه: محاولات متكررة لرمز المدير"
                val message = "فشل إدخال رمز PIN المدير $consecutiveFailedPinAttempts مرات أثناء ($actionLabel) بواسطة $actorName$photoSuffix."
                systemDao.insertNotification(
                    NotificationEntity(
                        title = title,
                        message = message,
                        type = "SECURITY_ALERT",
                        referenceId = actorId,
                        createdBy = actorId,
                        attachmentPath = capturedPhotoPath
                    )
                )
                localAlertNotifier.notifyUnusualActivity(title, message, isCritical = true)
            }
            false
        }
    }

    private fun formatPermissionsSummary(p: WorkerPermissions): String = buildList {
        if (p.canCreateSale) add("بيع")
        if (p.canViewCostPrice) add("تكلفة")
        if (p.canViewProfits) add("أرباح")
        if (p.canEditPrices) add("تعديل أسعار")
        if (p.canCancelInvoice) add("إلغاء فواتير")
        if (p.canViewReports) add("تقارير")
    }.joinToString("، ").ifBlank { "دون صلاحيات" }

    suspend fun toggleWorkerActive(
        workerId: String,
        active: Boolean
    ): Result<Unit> = runCatching {

        val current = _activeSession.value
            ?: error("يجب تسجيل الدخول")

        require(current.role == UserRole.ADMIN) {
            "هذا الإجراء محصور بالمدير فقط"
        }

        val target = userDao.getUserById(workerId)
            ?: error("العامل غير موجود")

        require(target.role != UserRole.ADMIN.name) {
            "لا يمكن إيقاف حساب المدير"
        }

        userDao.setWorkerActive(workerId, active)

        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = current.user.id,
                userName = current.user.name,
                actionType = if (active) {
                    "ACTIVATE_WORKER"
                } else {
                    "SUSPEND_WORKER"
                },
                entityType = "users",
                entityId = workerId,
                details = "${if (active) "تفعيل" else "إيقاف"} العامل: ${target.name}",
                oldValue = if (target.isActive) "نشط" else "موقوف",
                newValue = if (active) "نشط" else "موقوف",
                severity = "WARNING",
                createdBy = current.user.id
            )
        )
    }

    suspend fun deleteWorker(
        workerId: String
    ): Result<Unit> = runCatching {

        val current = _activeSession.value
            ?: error("يجب تسجيل الدخول")

        require(current.role == UserRole.ADMIN) {
            "حذف العمال محصور بالمدير فقط"
        }

        val target = userDao.getUserById(workerId)
            ?: error("العامل غير موجود")

        require(target.role != UserRole.ADMIN.name) {
            "لا يمكن حذف حساب المدير"
        }

        userDao.softDeleteWorker(workerId)

        systemDao.insertAuditLog(
            AuditLogEntity(
                userId = current.user.id,
                userName = current.user.name,
                actionType = "DELETE_WORKER",
                entityType = "users",
                entityId = workerId,
                details = "حذف حساب العامل: ${target.name}",
                oldValue = "حساب عامل نشط",
                newValue = "محذوف",
                severity = "WARNING",
                isUnusual = false,
                createdBy = current.user.id
            )
        )
    }

    suspend fun updateAdminSecurity(
        newPin: String?,
        biometricEnabled: Boolean,
        firebaseUser: FirebaseUser?
    ): Result<Unit> = runCatching {

        val current = _activeSession.value
            ?: error("يجب تسجيل الدخول")

        require(current.role == UserRole.ADMIN) {
            "تحديث أمان المدير محصور بالمدير فقط"
        }

        val admin = userDao.getAdminUser()
            ?: error("حساب المدير غير موجود")

        val (salt, hash) = if (!newPin.isNullOrBlank()) {
            require(newPin.length >= 4) {
                "رمز PIN يجب أن يكون 4 أرقام على الأقل"
            }

            val s = PinSecurity.generateSalt()
            s to PinSecurity.hashPin(newPin, s)
        } else {
            admin.pinSalt to admin.pinHash
        }

        val updated = admin.copy(
            pinSalt = salt,
            pinHash = hash,
            biometricEnabled = biometricEnabled,
            firebaseUid = firebaseUser?.uid ?: admin.firebaseUid,
            firebaseEmail = firebaseUser?.email ?: admin.firebaseEmail,
            updatedAt = System.currentTimeMillis()
        )

        userDao.updateUser(updated)
        _activeSession.value = current.copy(user = updated)
    }

    // Resolve Activity from any Context.

    private tailrec fun Context.findActivity(): Activity? =
        when (this) {
            is Activity -> this
            is ContextWrapper -> baseContext.findActivity()
            else -> null
        }

    /**
     * Safely resolves the Google Web OAuth Client ID.
     *
     * This avoids a compile-time reference to
     * R.string.default_web_client_id when google-services.json
     * is missing.
     */
    private fun resolveGoogleWebClientId(
        targetContext: Context
    ): String? = runCatching {

        val resourceId = targetContext.resources.getIdentifier(
            "default_web_client_id",
            "string",
            targetContext.packageName
        )

        if (resourceId == 0) {
            null
        } else {
            targetContext.getString(resourceId)
                .takeIf { it.isNotBlank() }
        }

    }.getOrNull()

    // Google Sign-In via Jetpack Credential Manager.
    // Optional Encrypted Google Drive Backup Only.

    open suspend fun signInWithGoogle(
        activityContext: Context,
        linkToLocalAdmin: Boolean = true
    ): Result<FirebaseUser> {

        val hostActivity = activityContext.findActivity()
            ?: return Result.failure(
                IllegalStateException(
                    "تعذر فتح نافذة تسجيل الدخول بـ Google من هذا السياق."
                )
            )

        val playStatus = runCatching {
            GoogleApiAvailability.getInstance()
                .isGooglePlayServicesAvailable(hostActivity)
        }.getOrDefault(ConnectionResult.SUCCESS)

        if (playStatus != ConnectionResult.SUCCESS) {

            val reason = when (playStatus) {

                ConnectionResult.SERVICE_VERSION_UPDATE_REQUIRED ->
                    "خدمات Google Play تحتاج إلى تحديث على الهاتف لتشغيل تسجيل الدخول بـ Google."

                ConnectionResult.SERVICE_DISABLED ->
                    "خدمات Google Play معطّلة على هذا الجهاز. فعّلها من إعدادات التطبيقات أو استخدم النسخ المحلي."

                else ->
                    "خدمات Google Play غير متوفرة على هذا الجهاز/المحاكي. يمكنك استخدام النسخ الاحتياطي المحلي (SAF و JSON)."
            }

            Log.w(
                "Auth",
                "Google Play Services unavailable: status=$playStatus"
            )

            return Result.failure(IllegalStateException(reason))
        }

        val credentialManager = CredentialManager.create(hostActivity)

        return try {

            val webClientId =
                resolveGoogleWebClientId(hostActivity)
                    ?: return Result.failure(
                        IllegalStateException(
                            "إعداد Google OAuth غير مكتمل: لم يتم العثور على Web Client ID."
                        )
                    )

            val signInOption =
                GetSignInWithGoogleOption.Builder(webClientId).build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val result = credentialManager.getCredential(
                hostActivity,
                request
            )

            val credential = result.credential

            if (
                credential is CustomCredential &&
                credential.type ==
                GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {

                val googleToken =
                    GoogleIdTokenCredential.createFrom(credential.data)

                val firebaseCred = GoogleAuthProvider.getCredential(
                    googleToken.idToken,
                    null
                )

                val authResult =
                    Firebase.auth.signInWithCredential(firebaseCred).await()

                val user = authResult.user
                    ?: error("فشل استلام بيانات حساب Google")

                // Link to Admin row only when explicitly requested (e.g. Google Drive backup)
                if (linkToLocalAdmin) {
                    userDao.getAdminUser()?.let { admin ->

                        val updatedAdmin = admin.copy(
                            firebaseUid = user.uid,
                            firebaseEmail = user.email,
                            updatedAt = System.currentTimeMillis()
                        )

                        userDao.updateUser(updatedAdmin)

                        val active = _activeSession.value

                        if (
                            active != null &&
                            active.user.id == updatedAdmin.id
                        ) {
                            _activeSession.value =
                                active.copy(user = updatedAdmin)
                        }
                    }
                }

                Result.success(user)

            } else {

                Result.failure(
                    IllegalStateException("نوع بيانات اعتماد غير مدعوم")
                )
            }

        } catch (e: GetCredentialCancellationException) {

            Log.w(
                "Auth",
                "Google Sign-In cancelled or dismissed: ${e.errorMessage ?: e.message}",
                e
            )

            Result.failure(
                IllegalStateException(
                    mapCredentialCancellationMessage(e)
                )
            )

        } catch (e: NoCredentialException) {

            Log.w(
                "Auth",
                "No Google credentials available on device: ${e.errorMessage ?: e.message}",
                e
            )

            Result.failure(
                IllegalStateException(
                    "لا يوجد حساب Google مفعّل على الهاتف حالياً. أضف حساب Google من إعدادات الجهاز ثم أعد المحاولة."
                )
            )

        } catch (e: GetCredentialProviderConfigurationException) {

            Log.w(
                "Auth",
                "Credential Manager provider configuration issue",
                e
            )

            Result.failure(
                IllegalStateException(
                    "مزوّد تسجيل الدخول بـ Google غير مهيأ على الجهاز (تأكد من تحديث خدمات Google Play)."
                )
            )

        } catch (e: GetCredentialUnsupportedException) {

            Log.w(
                "Auth",
                "Credential Manager unsupported on device",
                e
            )

            Result.failure(
                IllegalStateException(
                    "هذا الجهاز لا يدعم تسجيل الدخول عبر Google (بدون خدمات Google Play). استخدم النسخ المحلي (SAF و JSON)."
                )
            )

        } catch (e: GetCredentialInterruptedException) {

            Log.w(
                "Auth",
                "Google Sign-In interrupted",
                e
            )

            Result.failure(
                IllegalStateException(
                    "تمت مقاطعة تسجيل الدخول بحساب Google، يرجى المحاولة مرة أخرى."
                )
            )

        } catch (e: GetCredentialException) {

            Log.e(
                "Auth",
                "Credential Manager error: ${e.type} / ${e.errorMessage ?: e.message}",
                e
            )

            Result.failure(
                IllegalStateException(mapGenericCredentialError(e))
            )

        } catch (e: FirebaseNetworkException) {

            Log.w(
                "Auth",
                "Firebase network error during Google Sign-In",
                e
            )

            Result.failure(
                IllegalStateException(
                    "تعذر الاتصال بالإنترنت أثناء تسجيل الدخول بحساب Google."
                )
            )

        } catch (e: FirebaseAuthException) {

            Log.e(
                "Auth",
                "FirebaseAuth error: ${e.errorCode}",
                e
            )

            val msg =
                if (e.errorCode == "ERROR_OPERATION_NOT_ALLOWED") {
                    "تسجيل الدخول بـ Google غير مفعّل في إعدادات Firebase Authentication."
                } else {
                    "تعذر التحقق من حساب Google في Firebase (${e.errorCode})."
                }

            Result.failure(IllegalStateException(msg))

        } catch (e: Exception) {

            Log.e(
                "Auth",
                "Google Sign-In failed",
                e
            )

            Result.failure(e)
        }
    }

    private fun mapCredentialCancellationMessage(
        e: GetCredentialCancellationException
    ): String {

        val raw =
            "${e.errorMessage ?: ""} ${e.message ?: ""}".lowercase()

        return when {

            raw.contains("temporarily blocked") ||
            raw.contains("28436") ||
            raw.contains("too many") ->

                "تم تعليق نافذة Google مؤقتاً بسبب تكرار الإلغاء. انتظر قليلاً أو امسح ذاكرة خدمات Google Play المؤقتة وأعد المحاولة."

            raw.contains("cannot find") ||
            raw.contains("no credential") ||
            raw.contains("no account") ->

                "لا يوجد حساب Google مسجّل على الجهاز. أضف حساب Google من إعدادات الهاتف وتأكد من تفعيل متجر Google Play."

            raw.contains("developer") ||
            raw.contains("10:") ||
            raw.contains("sha") ||
            raw.contains("client") ||
            raw.contains("validate") ->

                "رفضت Google الطلب بسبب عدم تطابق بصمة التوقيع SHA-1 أو إعدادات OAuth في Firebase/Google Cloud."

            else ->

                "تم إلغاء تسجيل الدخول بحساب Google. إذا لم تضغط إلغاء، تأكد من وجود حساب Google نشط على الهاتف وتحديث خدمات Google Play واتصال الإنترنت."
        }
    }

    private fun mapGenericCredentialError(
        e: GetCredentialException
    ): String {

        val raw =
            "${e.errorMessage ?: ""} ${e.message ?: ""}".lowercase()

        return when {

            raw.contains("10:") ||
            raw.contains("developer_error") ||
            raw.contains("sha") ->

                "خطأ إعداد OAuth/SHA-1 في Firebase أو Google Cloud. تأكد من مطابقة بصمة SHA-1 الظاهرة في إعدادات النسخ الاحتياطي."

            raw.contains("network") ||
            raw.contains("7:") ->

                "تعذر الاتصال بخوادم Google، يرجى فحص الإنترنت والمحاولة مرة أخرى."

            else ->

                "تعذر تسجيل الدخول بحساب Google (${e.errorMessage ?: e.localizedMessage ?: "خطأ غير معروف"})."
        }
    }

    suspend fun attemptSilentGoogleSignIn(): FirebaseUser? {

        Firebase.auth.currentUser?.let {
            return it
        }

        return try {

            val credentialManager = CredentialManager.create(context)

            val webClientId =
                resolveGoogleWebClientId(context) ?: return null

            val option = GetGoogleIdOption.Builder()
                .setFilterByAuthorizedAccounts(true)
                .setServerClientId(webClientId)
                .build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(option)
                .build()

            val result = credentialManager.getCredential(
                context,
                request
            )

            val credential = result.credential

            if (
                credential is CustomCredential &&
                credential.type ==
                GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL
            ) {

                val googleToken =
                    GoogleIdTokenCredential.createFrom(credential.data)

                val firebaseCred = GoogleAuthProvider.getCredential(
                    googleToken.idToken,
                    null
                )

                Firebase.auth.signInWithCredential(firebaseCred)
                    .await()
                    .user

            } else {
                null
            }

        } catch (_: Exception) {
            null
        }
    }

    open suspend fun signOutFirebase() {

        withContext(NonCancellable) {

            runCatching {
                withTimeoutOrNull(1200L) {
                    CredentialManager.create(context)
                        .clearCredentialState(
                            ClearCredentialStateRequest()
                        )
                }
            }

            runCatching {
                Firebase.auth.signOut()
            }
        }
    }
}
