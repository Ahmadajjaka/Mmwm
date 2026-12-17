package com.example.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.FormatPaint
import androidx.compose.material.icons.filled.Hardware
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Park
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.R

data class CategoryVisualSpec(
    @DrawableRes val imageRes: Int,
    @DrawableRes val bannerRes: Int,
    val icon: ImageVector,
    val tileGradientStart: Color,
    val tileGradientEnd: Color,
    val subFilters: List<String>,
    val bannerSubtitle: String
)

object MamoCategoryVisuals {
    fun resolve(categoryName: String, index: Int = 0): CategoryVisualSpec {
        val norm = categoryName.trim().lowercase()
        return when {
            norm.contains("كهرب") || norm.contains("اضاء") || norm.contains("إضاء") || norm.contains("سلك") -> CategoryVisualSpec(
                imageRes = R.drawable.cat_electrical,
                bannerRes = R.drawable.banner_electrical_tools,
                icon = Icons.Filled.ElectricBolt,
                tileGradientStart = Color(0xFF16A34A),
                tileGradientEnd = Color(0xFF15803D),
                subFilters = listOf("الكل", "الإضاءة", "الأسلاك", "المفاتيح والقوابس", "القواطع"),
                bannerSubtitle = "جودة عالية .. أمان أكبر"
            )
            norm.contains("يدو") || norm.contains("عدد") || norm.contains("مفك") || norm.contains("مطرقة") -> CategoryVisualSpec(
                imageRes = R.drawable.cat_hand_tools,
                bannerRes = R.drawable.hero_home_tools,
                icon = Icons.Filled.Build,
                tileGradientStart = Color(0xFFF5820D),
                tileGradientEnd = Color(0xFFEA580C),
                subFilters = listOf("الكل", "مفكات ومفاتيح", "مطارق وكماشات", "أمتار القياس"),
                bannerSubtitle = "متانة احترافية لكل ورشة"
            )
            norm.contains("دهان") || norm.contains("صبغ") || norm.contains("بوية") || norm.contains("طلاء") -> CategoryVisualSpec(
                imageRes = R.drawable.cat_paints,
                bannerRes = R.drawable.banner_paints_tools,
                icon = Icons.Filled.FormatPaint,
                tileGradientStart = Color(0xFF0E4D8B),
                tileGradientEnd = Color(0xFF0A3463),
                subFilters = listOf("الكل", "الدهانات", "أدوات الدهان", "إكسسوارات", "المذيبات"),
                bannerSubtitle = "ألوان تدوم .. نتائج مميزة"
            )
            norm.contains("سباك") || norm.contains("مياه") || norm.contains("صح") || norm.contains("مواسير") -> CategoryVisualSpec(
                imageRes = R.drawable.cat_plumbing,
                bannerRes = R.drawable.hero_home_tools,
                icon = Icons.Filled.WaterDrop,
                tileGradientStart = Color(0xFF0891B2),
                tileGradientEnd = Color(0xFF0E7490),
                subFilters = listOf("الكل", "المواسير", "المحابس والخلاطات", "وصلات السباكة"),
                bannerSubtitle = "حلول سباكة متكاملة وعملية"
            )
            norm.contains("تثبيت") || norm.contains("مسمار") || norm.contains("مسامير") || norm.contains("برغ") || norm.contains("براغ") -> CategoryVisualSpec(
                imageRes = R.drawable.cat_fasteners,
                bannerRes = R.drawable.hero_home_tools,
                icon = Icons.Filled.Hardware,
                tileGradientStart = Color(0xFF22C55E),
                tileGradientEnd = Color(0xFF16A34A),
                subFilters = listOf("الكل", "براغي خشب وحديد", "مسامير", "مفصلات وزوايا"),
                bannerSubtitle = "تثبيت محكم لجميع المشاريع"
            )
            norm.contains("بناء") || norm.contains("إسمنت") || norm.contains("اسمنت") || norm.contains("مواد") -> CategoryVisualSpec(
                imageRes = R.drawable.cat_building,
                bannerRes = R.drawable.hero_home_tools,
                icon = Icons.Filled.Construction,
                tileGradientStart = Color(0xFF0A35E8),
                tileGradientEnd = Color(0xFF0728B8),
                subFilters = listOf("الكل", "مواد التأسيس", "العدد الإنشائية", "مستلزمات التشطيب"),
                bannerSubtitle = "أساس قوي لكل مشروع بناء"
            )
            norm.contains("سلام") || norm.contains("أمان") || norm.contains("امان") || norm.contains("خوذ") -> CategoryVisualSpec(
                imageRes = R.drawable.cat_safety,
                bannerRes = R.drawable.hero_home_helmet,
                icon = Icons.Filled.HealthAndSafety,
                tileGradientStart = Color(0xFFD97706),
                tileGradientEnd = Color(0xFFB45309),
                subFilters = listOf("الكل", "خوذ ونظارات", "قفازات عمل", "أحذية سلامة"),
                bannerSubtitle = "حماية موثوقة في موقع العمل"
            )
            norm.contains("حدائق") || norm.contains("حديق") || norm.contains("زراع") -> CategoryVisualSpec(
                imageRes = R.drawable.cat_garden,
                bannerRes = R.drawable.hero_home_tools,
                icon = Icons.Filled.Park,
                tileGradientStart = Color(0xFF15803D),
                tileGradientEnd = Color(0xFF166534),
                subFilters = listOf("الكل", "أدوات تقليم", "مستلزمات الري", "عربات وحدائق"),
                bannerSubtitle = "عناية متكاملة بالحدائق والمساحات"
            )
            else -> {
                val fallbacks = listOf(
                    CategoryVisualSpec(R.drawable.cat_electrical, R.drawable.banner_electrical_tools, Icons.Filled.Category, Color(0xFF16A34A), Color(0xFF15803D), listOf("الكل", "الأكثر طلباً", "متوفر"), "جودة عالية لجميع احتياجاتك"),
                    CategoryVisualSpec(R.drawable.cat_hand_tools, R.drawable.hero_home_tools, Icons.Filled.Build, Color(0xFFF5820D), Color(0xFFEA580C), listOf("الكل", "الأكثر طلباً", "متوفر"), "أدوات عملية لكل مشروع"),
                    CategoryVisualSpec(R.drawable.cat_paints, R.drawable.banner_paints_tools, Icons.Filled.FormatPaint, Color(0xFF0E4D8B), Color(0xFF0A3463), listOf("الكل", "الأكثر طلباً", "متوفر"), "خيارات متنوعة بجودة موثوقة"),
                    CategoryVisualSpec(R.drawable.cat_fasteners, R.drawable.hero_home_tools, Icons.Filled.Hardware, Color(0xFF22C55E), Color(0xFF16A34A), listOf("الكل", "الأكثر طلباً", "متوفر"), "متوفرة الآن في متجر المامو")
                )
                fallbacks[index.mod(fallbacks.size)]
            }
        }
    }
}
