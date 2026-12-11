package com.example.core.export

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.engine.NumberFormatter
import com.example.domain.model.AnalyzedImportRow
import com.example.domain.model.BulkImportField
import com.example.domain.model.CurrencyCode
import com.example.domain.model.HardwareCategorySpec
import com.example.domain.model.RawSpreadsheetTable
import com.example.domain.model.SupportedProductUnits
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.io.OutputStream
import java.math.BigDecimal
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Pure Android-SDK OOXML (.xlsx) & UTF-8 CSV streaming spreadsheet engine for MAMO Accounting.
 * Supports reading/writing 5,000+ hardware inventory rows cleanly offline with zero bloat.
 */
object SpreadsheetEngine {

    val OFFICIAL_HEADERS: List<String> = listOf(
        BulkImportField.SKU.labelAr,
        BulkImportField.NAME.labelAr,
        BulkImportField.CATEGORY.labelAr,
        BulkImportField.UNIT.labelAr,
        BulkImportField.QUANTITY.labelAr,
        BulkImportField.PURCHASE_PRICE.labelAr,
        BulkImportField.RETAIL_PRICE.labelAr,
        BulkImportField.WHOLESALE_PRICE.labelAr,
        BulkImportField.MIN_STOCK.labelAr,
        BulkImportField.BARCODE.labelAr,
        BulkImportField.SUPPLIER.labelAr,
        BulkImportField.NOTES.labelAr
    )

    private val OFFICIAL_SAMPLE_ROWS: List<List<String>> = listOf(
        listOf("ELE-1001", "قابس كهربائي ثلاثي 16 أمبير", "ELE", "قطعة", "120", "1.25", "2.00", "1.65", "15", "629100001001", "شركة النور للتجهيزات الكهربائية", "مقاوم للحرارة"),
        listOf("SAN-2001", "خلاط مغسلة كروم أصلي", "SAN", "طقم", "35", "14.00", "21.00", "18.00", "5", "629100002001", "مؤسسة الفرات الصحية", "ضمان سنتين"),
        listOf("BLD-3001", "إسمنت أبيض مقاوم للرطوبة 5 كغ", "BLD", "كيلو", "250", "0.45", "0.80", "0.65", "30", "629100003001", "مستودع الشام لمواد البناء", "تعبئة محكمة"),
        listOf("GEN-4001", "طقم مفكات فحص وبراغي مغناطيسية", "GEN", "علبة", "60", "4.50", "7.50", "6.00", "10", "629100004001", "تجارة المامو العامة", "6 قطع داخل العلبة")
    )

    private val HEADER_ALIASES: Map<BulkImportField, List<String>> = mapOf(
        BulkImportField.SKU to listOf("رمز الصنف", "كود الصنف", "الرمز", "sku", "item code", "code", "product code", "كود"),
        BulkImportField.NAME to listOf("اسم الصنف", "الاسم", "اسم المادة", "الصنف", "name", "product name", "item name", "title", "المادة"),
        BulkImportField.CATEGORY to listOf("التصنيف", "الفئة", "القسم", "المجموعة", "category", "cat", "group"),
        BulkImportField.UNIT to listOf("الوحدة", "وحدة القياس", "وحدة البيع", "unit", "uom", "retail unit"),
        BulkImportField.QUANTITY to listOf("الكمية", "المخزون", "الرصيد", "العدد", "quantity", "qty", "stock", "on hand"),
        BulkImportField.PURCHASE_PRICE to listOf("سعر الشراء", "سعر التكلفة", "التكلفة", "شراء", "purchase price", "cost", "cost price", "buy price"),
        BulkImportField.RETAIL_PRICE to listOf("سعر البيع مفرق", "سعر المفرق", "سعر البيع", "مفرق", "retail price", "sell price", "price", "retail"),
        BulkImportField.WHOLESALE_PRICE to listOf("سعر البيع جملة", "سعر الجملة", "جملة", "wholesale price", "wholesale"),
        BulkImportField.MIN_STOCK to listOf("الحد الأدنى للمخزون", "الحد الادنى للمخزون", "الحد الأدنى", "حد التنبيه", "min stock", "min alert", "reorder level", "min qty"),
        BulkImportField.BARCODE to listOf("الباركود", "باركود", "barcode", "ean", "upc", "ean13"),
        BulkImportField.SUPPLIER to listOf("المورد", "اسم المورد", "الشركة الموردة", "supplier", "vendor"),
        BulkImportField.NOTES to listOf("الملاحظات", "ملاحظات", "الوصف", "notes", "note", "remarks", "description"),
        BulkImportField.CURRENCY to listOf("العملة", "عملة السعر", "currency", "curr")
    )

    fun readSpreadsheet(context: Context, uri: Uri): RawSpreadsheetTable {
        val displayName = resolveFileName(context, uri)
        val tempFile = File.createTempFile("mamo_import_", ".tmp", context.cacheDir)
        try {
            context.contentResolver.openInputStream(uri)?.use { inp ->
                tempFile.outputStream().use { out -> inp.copyTo(out) }
            } ?: error("تعذر فتح الملف المختار من النظام")
            return readSpreadsheetFile(tempFile, displayName)
        } finally {
            tempFile.delete()
        }
    }

    fun readSpreadsheetFile(file: File, displayName: String = file.name): RawSpreadsheetTable {
        require(file.exists() && file.length() > 0L) { "الملف المختار فارغ" }
        val isZipXlsx = file.inputStream().use { inp ->
            val magic = ByteArray(4)
            val read = inp.read(magic)
            read == 4 && magic[0] == 0x50.toByte() && magic[1] == 0x4B.toByte()
        }
        return if (isZipXlsx || displayName.endsWith(".xlsx", ignoreCase = true)) {
            readXlsxFile(file, displayName)
        } else {
            require(!displayName.endsWith(".xls", ignoreCase = true)) {
                "صيغة .xls القديمة غير مدعومة، يرجى حفظ الملف بصيغة .xlsx أو .csv (UTF-8)"
            }
            file.inputStream().use { inp -> readCsv(inp, displayName) }
        }
    }

    fun readXlsx(inputStream: InputStream, fileName: String = "import.xlsx"): RawSpreadsheetTable {
        val tempFile = File.createTempFile("mamo_xlsx_", ".xlsx")
        try {
            tempFile.outputStream().use { out -> inputStream.copyTo(out) }
            return readXlsxFile(tempFile, fileName)
        } finally {
            tempFile.delete()
        }
    }

    private fun readXlsxFile(file: File, fileName: String): RawSpreadsheetTable {
        ZipFile(file).use { zip ->
            val sharedStrings = readSharedStringsFromZip(zip)
            val sheetEntryName = resolveFirstSheetEntryName(zip)
            val sheetEntry = zip.getEntry(sheetEntryName)
                ?: zip.entries().asSequence().firstOrNull {
                    it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml")
                }
                ?: error("ملف Excel لا يحتوي على ورقة عمل صالحة (worksheet)")

            val allRows = zip.getInputStream(sheetEntry).use { sheetStream ->
                parseWorksheetRows(BufferedInputStream(sheetStream), sharedStrings)
            }
            val nonEmptyRows = allRows.filter { row -> row.any { it.isNotBlank() } }
            require(nonEmptyRows.isNotEmpty()) { "ورقة العمل في ملف Excel فارغة" }

            val rawHeaders = nonEmptyRows.first().mapIndexed { idx, h ->
                h.trim().ifBlank { "عمود ${idx + 1}" }
            }
            val colCount = rawHeaders.size
            val dataRows = nonEmptyRows.drop(1).map { row ->
                if (row.size >= colCount) row.take(colCount)
                else row + List(colCount - row.size) { "" }
            }
            return RawSpreadsheetTable(
                fileName = fileName,
                format = "XLSX",
                headers = rawHeaders,
                rows = dataRows
            )
        }
    }

    private fun readSharedStringsFromZip(zip: ZipFile): List<String> {
        val entry = zip.getEntry("xl/sharedStrings.xml") ?: return emptyList()
        val strings = ArrayList<String>(1024)
        zip.getInputStream(entry).use { inp ->
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            parser.setInput(BufferedInputStream(inp), Charsets.UTF_8.name())
            var insideSi = false
            var insideT = false
            val currentText = StringBuilder()
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> {
                        val tag = localXmlName(parser.name)
                        if (tag == "si") {
                            insideSi = true
                            currentText.clear()
                        } else if (insideSi && tag == "t") {
                            insideT = true
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (insideSi && insideT) {
                            currentText.append(parser.text.orEmpty())
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        val tag = localXmlName(parser.name)
                        if (tag == "t") {
                            insideT = false
                        } else if (tag == "si") {
                            insideSi = false
                            strings.add(currentText.toString())
                        }
                    }
                }
                event = parser.next()
            }
        }
        return strings
    }

    private fun resolveFirstSheetEntryName(zip: ZipFile): String {
        val workbookEntry = zip.getEntry("xl/workbook.xml") ?: return "xl/worksheets/sheet1.xml"
        val relsEntry = zip.getEntry("xl/_rels/workbook.xml.rels") ?: return "xl/worksheets/sheet1.xml"
        var firstRid: String? = null
        zip.getInputStream(workbookEntry).use { inp ->
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            parser.setInput(BufferedInputStream(inp), Charsets.UTF_8.name())
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && localXmlName(parser.name) == "sheet") {
                    for (i in 0 until parser.attributeCount) {
                        val attr = localXmlName(parser.getAttributeName(i))
                        if (attr == "id") {
                            firstRid = parser.getAttributeValue(i)
                            break
                        }
                    }
                    if (firstRid != null) break
                }
                event = parser.next()
            }
        }
        if (firstRid == null) return "xl/worksheets/sheet1.xml"
        zip.getInputStream(relsEntry).use { inp ->
            val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
            parser.setInput(BufferedInputStream(inp), Charsets.UTF_8.name())
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && localXmlName(parser.name) == "Relationship") {
                    var id: String? = null
                    var target: String? = null
                    for (i in 0 until parser.attributeCount) {
                        when (localXmlName(parser.getAttributeName(i))) {
                            "Id" -> id = parser.getAttributeValue(i)
                            "Target" -> target = parser.getAttributeValue(i)
                        }
                    }
                    if (id == firstRid && !target.isNullOrBlank()) {
                        val cleaned = target.trimStart('/')
                        return if (cleaned.startsWith("xl/")) cleaned else "xl/$cleaned"
                    }
                }
                event = parser.next()
            }
        }
        return "xl/worksheets/sheet1.xml"
    }

    private fun parseWorksheetRows(
        inputStream: InputStream,
        sharedStrings: List<String>
    ): List<List<String>> {
        val parser = XmlPullParserFactory.newInstance().apply { isNamespaceAware = false }.newPullParser()
        parser.setInput(inputStream, Charsets.UTF_8.name())

        val rows = ArrayList<List<String>>(1024)
        var currentRowCells = ArrayList<String>(16)
        var inRow = false
        var inCell = false
        var cellType = ""
        var cellColIndex = 0
        var nextSequentialCol = 0
        var inValue = false
        var inInlineStr = false
        var inInlineText = false
        val valueBuilder = StringBuilder()

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    when (localXmlName(parser.name)) {
                        "row" -> {
                            inRow = true
                            currentRowCells = ArrayList(16)
                            nextSequentialCol = 0
                        }
                        "c" -> if (inRow) {
                            inCell = true
                            val ref = parser.getAttributeValue(null, "r")
                            cellType = parser.getAttributeValue(null, "t").orEmpty()
                            cellColIndex = if (!ref.isNullOrBlank()) {
                                columnIndexFromCellRef(ref)
                            } else {
                                nextSequentialCol
                            }
                            nextSequentialCol = cellColIndex + 1
                            valueBuilder.clear()
                        }
                        "v" -> if (inCell) {
                            inValue = true
                            valueBuilder.clear()
                        }
                        "is" -> if (inCell) {
                            inInlineStr = true
                            valueBuilder.clear()
                        }
                        "t" -> if (inCell && inInlineStr) {
                            inInlineText = true
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    if (inValue || inInlineText) {
                        valueBuilder.append(parser.text.orEmpty())
                    }
                }
                XmlPullParser.END_TAG -> {
                    when (localXmlName(parser.name)) {
                        "v" -> inValue = false
                        "t" -> inInlineText = false
                        "is" -> inInlineStr = false
                        "c" -> if (inCell) {
                            inCell = false
                            val raw = valueBuilder.toString()
                            val decoded = when (cellType) {
                                "s" -> {
                                    val idx = raw.trim().toIntOrNull()
                                    if (idx != null && idx in sharedStrings.indices) sharedStrings[idx] else raw
                                }
                                "b" -> if (raw.trim() == "1") "TRUE" else "FALSE"
                                "inlineStr", "str", "e" -> raw
                                else -> cleanNumericCellText(raw)
                            }
                            while (currentRowCells.size <= cellColIndex) {
                                currentRowCells.add("")
                            }
                            currentRowCells[cellColIndex] = decoded.trim()
                        }
                        "row" -> if (inRow) {
                            inRow = false
                            rows.add(currentRowCells)
                        }
                    }
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun cleanNumericCellText(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        if (!trimmed.contains('.') && !trimmed.contains('E', ignoreCase = true)) return trimmed
        return runCatching {
            val bd = BigDecimal(trimmed).stripTrailingZeros()
            if (bd.scale() <= 0) bd.toPlainString() else bd.toPlainString()
        }.getOrDefault(trimmed)
    }

    private fun columnIndexFromCellRef(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return (col - 1).coerceAtLeast(0)
    }

    private fun localXmlName(name: String?): String {
        if (name.isNullOrEmpty()) return ""
        val idx = name.indexOf(':')
        return if (idx >= 0) name.substring(idx + 1) else name
    }

    fun readCsv(inputStream: InputStream, fileName: String = "import.csv"): RawSpreadsheetTable {
        val text = BufferedReader(InputStreamReader(inputStream, Charsets.UTF_8)).use { it.readText() }
            .removePrefix("\uFEFF")
        require(text.isNotBlank()) { "ملف CSV فارغ" }

        val firstLine = text.lineSequence().firstOrNull { it.isNotBlank() }.orEmpty()
        val delimiter = detectCsvDelimiter(firstLine)
        val parsedRows = parseRfc4180Csv(text, delimiter)
            .filter { row -> row.any { it.isNotBlank() } }
        require(parsedRows.isNotEmpty()) { "ملف CSV لا يحتوي على بيانات صالحة" }

        val rawHeaders = parsedRows.first().mapIndexed { idx, h ->
            h.trim().ifBlank { "عمود ${idx + 1}" }
        }
        val colCount = rawHeaders.size
        val dataRows = parsedRows.drop(1).map { row ->
            if (row.size >= colCount) row.take(colCount)
            else row + List(colCount - row.size) { "" }
        }
        return RawSpreadsheetTable(
            fileName = fileName,
            format = "CSV",
            headers = rawHeaders,
            rows = dataRows
        )
    }

    private fun detectCsvDelimiter(headerLine: String): Char {
        var inQuotes = false
        var commas = 0
        var semis = 0
        var tabs = 0
        for (ch in headerLine) {
            when (ch) {
                '"' -> inQuotes = !inQuotes
                ',' -> if (!inQuotes) commas++
                ';' -> if (!inQuotes) semis++
                '\t' -> if (!inQuotes) tabs++
            }
        }
        return when {
            semis > commas && semis >= tabs -> ';'
            tabs > commas && tabs > semis -> '\t'
            else -> ','
        }
    }

    private fun parseRfc4180Csv(content: String, delimiter: Char): List<List<String>> {
        val rows = ArrayList<List<String>>(1024)
        var currentRow = ArrayList<String>(16)
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0
        val len = content.length
        while (i < len) {
            val ch = content[i]
            if (inQuotes) {
                if (ch == '"') {
                    if (i + 1 < len && content[i + 1] == '"') {
                        currentField.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    currentField.append(ch)
                }
            } else {
                when (ch) {
                    '"' -> inQuotes = true
                    delimiter -> {
                        currentRow.add(currentField.toString().trim())
                        currentField.clear()
                    }
                    '\r' -> {
                        if (i + 1 < len && content[i + 1] == '\n') i++
                        currentRow.add(currentField.toString().trim())
                        currentField.clear()
                        rows.add(currentRow)
                        currentRow = ArrayList(16)
                    }
                    '\n' -> {
                        currentRow.add(currentField.toString().trim())
                        currentField.clear()
                        rows.add(currentRow)
                        currentRow = ArrayList(16)
                    }
                    else -> currentField.append(ch)
                }
            }
            i++
        }
        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString().trim())
            rows.add(currentRow)
        }
        return rows
    }

    fun writeOfficialTemplateXlsx(outputStream: OutputStream) {
        writeXlsx(
            outputStream = outputStream,
            sheetName = "قالب الأصناف",
            headers = OFFICIAL_HEADERS,
            rows = OFFICIAL_SAMPLE_ROWS
        )
    }

    fun writeOfficialTemplateCsv(outputStream: OutputStream) {
        writeCsv(
            outputStream = outputStream,
            headers = OFFICIAL_HEADERS,
            rows = OFFICIAL_SAMPLE_ROWS
        )
    }

    fun writeErrorsReportXlsx(outputStream: OutputStream, failedRows: List<AnalyzedImportRow>) {
        val headers = listOf("رقم الصف") + OFFICIAL_HEADERS + listOf("سبب الخطأ")
        val rows = failedRows.map { r ->
            listOf(
                r.rowNumber.toString(),
                r.sku,
                r.name,
                r.categoryInput.ifBlank { r.categoryCode },
                r.unit,
                trimZero(r.quantity),
                trimZero(r.purchasePrice),
                trimZero(r.retailPrice),
                trimZero(r.wholesalePrice),
                trimZero(r.minAlertQuantity),
                r.barcode.orEmpty(),
                r.supplierName.orEmpty(),
                r.notes.orEmpty(),
                r.errorReasons.joinToString(" | ")
            )
        }
        writeXlsx(
            outputStream = outputStream,
            sheetName = "أخطاء الاستيراد",
            headers = headers,
            rows = rows
        )
    }

    fun writeErrorsReportCsv(outputStream: OutputStream, failedRows: List<AnalyzedImportRow>) {
        val headers = listOf("رقم الصف") + OFFICIAL_HEADERS + listOf("سبب الخطأ")
        val rows = failedRows.map { r ->
            listOf(
                r.rowNumber.toString(),
                r.sku,
                r.name,
                r.categoryInput.ifBlank { r.categoryCode },
                r.unit,
                trimZero(r.quantity),
                trimZero(r.purchasePrice),
                trimZero(r.retailPrice),
                trimZero(r.wholesalePrice),
                trimZero(r.minAlertQuantity),
                r.barcode.orEmpty(),
                r.supplierName.orEmpty(),
                r.notes.orEmpty(),
                r.errorReasons.joinToString(" | ")
            )
        }
        writeCsv(outputStream, headers, rows)
    }

    fun writeCsv(outputStream: OutputStream, headers: List<String>, rows: List<List<String>>) {
        val writer = outputStream.bufferedWriter(Charsets.UTF_8)
        writer.write("\uFEFF")
        writer.write(headers.joinToString(",") { escapeCsvCell(it) })
        writer.write("\r\n")
        for (row in rows) {
            writer.write(row.joinToString(",") { escapeCsvCell(it) })
            writer.write("\r\n")
        }
        writer.flush()
    }

    private fun escapeCsvCell(cell: String): String {
        val trimmed = cell.trimStart()
        val first = trimmed.firstOrNull()
        val isDangerous = first != null && (
            first == '=' || first == '+' || first == '@' ||
                cell.firstOrNull() == '\t' || cell.firstOrNull() == '\r' ||
                (first == '-' && trimmed.toDoubleOrNull()?.isFinite() != true)
            )
        val safe = if (isDangerous) "'$cell" else cell
        val escaped = safe.replace("\"", "\"\"")
        return "\"$escaped\""
    }

    fun writeXlsx(
        outputStream: OutputStream,
        sheetName: String,
        headers: List<String>,
        rows: List<List<String>>
    ) {
        val sharedMap = LinkedHashMap<String, Int>(512)
        val sharedList = ArrayList<String>(512)
        fun intern(value: String): Int {
            return sharedMap.getOrPut(value) {
                val idx = sharedList.size
                sharedList.add(value)
                idx
            }
        }

        // Pre-intern all header & string cells so sharedStrings count matches sheet indices
        val headerIndices = headers.map { intern(it) }
        val encodedRows = ArrayList<List<CellWriteSpec>>(rows.size)
        for (row in rows) {
            val specs = ArrayList<CellWriteSpec>(headers.size)
            for (c in headers.indices) {
                val raw = row.getOrElse(c) { "" }
                val numeric = parsePureDecimalForExcel(raw, c)
                if (numeric != null) {
                    specs.add(CellWriteSpec(isNumeric = true, numericLiteral = numeric, sharedIdx = -1))
                } else {
                    specs.add(CellWriteSpec(isNumeric = false, numericLiteral = "", sharedIdx = intern(raw)))
                }
            }
            encodedRows.add(specs)
        }

        val safeSheetName = sheetName.replace(Regex("[\\\\/?*\\[\\]:]"), " ").take(31).ifBlank { "Sheet1" }
        ZipOutputStream(BufferedOutputStream(outputStream)).use { zos ->
            writeZipEntry(zos, "[Content_Types].xml") { w ->
                w.write(
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
  <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
  <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
  <Override PartName="/xl/sharedStrings.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sharedStrings+xml"/>
</Types>"""
                )
            }

            writeZipEntry(zos, "_rels/.rels") { w ->
                w.write(
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
                )
            }

            writeZipEntry(zos, "xl/_rels/workbook.xml.rels") { w ->
                w.write(
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
  <Relationship Id="rId2" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
  <Relationship Id="rId3" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/sharedStrings" Target="sharedStrings.xml"/>
</Relationships>"""
                )
            }

            writeZipEntry(zos, "xl/workbook.xml") { w ->
                w.write(
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
    <sheet name="${escapeXml(safeSheetName)}" sheetId="1" r:id="rId1"/>
  </sheets>
</workbook>"""
                )
            }

            writeZipEntry(zos, "xl/styles.xml") { w ->
                w.write(
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <fonts count="2">
    <font><sz val="11"/><name val="Calibri"/></font>
    <font><b/><sz val="11"/><color rgb="FFFFFFFF"/><name val="Calibri"/></font>
  </fonts>
  <fills count="3">
    <fill><patternFill patternType="none"/></fill>
    <fill><patternFill patternType="gray125"/></fill>
    <fill><patternFill patternType="solid"><fgColor rgb="FF1A334D"/><bgColor indexed="64"/></patternFill></fill>
  </fills>
  <borders count="2">
    <border><left/><right/><top/><bottom/><diagonal/></border>
    <border><left style="thin"/><right style="thin"/><top style="thin"/><bottom style="thin"/><diagonal/></border>
  </borders>
  <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
  <cellXfs count="2">
    <xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1"/>
    <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>
  </cellXfs>
</styleSheet>"""
                )
            }

            writeZipEntry(zos, "xl/sharedStrings.xml") { w ->
                w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                w.write("""<sst xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" count="${sharedList.size}" uniqueCount="${sharedList.size}">""")
                for (s in sharedList) {
                    w.write("<si><t xml:space=\"preserve\">")
                    w.write(escapeXml(s))
                    w.write("</t></si>")
                }
                w.write("</sst>")
            }

            writeZipEntry(zos, "xl/worksheets/sheet1.xml") { w ->
                w.write("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>""")
                w.write("""<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">""")
                w.write("""<sheetViews><sheetView rightToLeft="1" workbookViewId="0"/></sheetViews>""")
                w.write("""<cols>""")
                for (i in headers.indices) {
                    val colNum = i + 1
                    w.write("""<col min="$colNum" max="$colNum" width="18" customWidth="1"/>""")
                }
                w.write("""</cols><sheetData>""")

                // Header row
                w.write("""<row r="1" ht="26" customHeight="1">""")
                headerIndices.forEachIndexed { colIdx, strIdx ->
                    val cellRef = "${colLetters(colIdx)}1"
                    w.write("""<c r="$cellRef" t="s" s="1"><v>$strIdx</v></c>""")
                }
                w.write("</row>")

                // Data rows
                encodedRows.forEachIndexed { rowOffset, rowSpecs ->
                    val excelRowNum = rowOffset + 2
                    w.write("""<row r="$excelRowNum">""")
                    rowSpecs.forEachIndexed { colIdx, spec ->
                        val cellRef = "${colLetters(colIdx)}$excelRowNum"
                        if (spec.isNumeric) {
                            w.write("""<c r="$cellRef" s="0"><v>${spec.numericLiteral}</v></c>""")
                        } else {
                            w.write("""<c r="$cellRef" t="s" s="0"><v>${spec.sharedIdx}</v></c>""")
                        }
                    }
                    w.write("</row>")
                }

                w.write("</sheetData></worksheet>")
            }
        }
    }

    private data class CellWriteSpec(
        val isNumeric: Boolean,
        val numericLiteral: String,
        val sharedIdx: Int
    )

    private fun parsePureDecimalForExcel(raw: String, colIndex: Int): String? {
        if (raw.isBlank()) return null
        // Preserve SKU & Barcode leading zeros by keeping them as shared strings!
        val header = OFFICIAL_HEADERS.getOrNull(colIndex)
        if (header == BulkImportField.SKU.labelAr || header == BulkImportField.BARCODE.labelAr) return null
        if (raw.startsWith("0") && raw.length > 1 && !raw.startsWith("0.")) return null
        val normalized = normalizeDigitsToAscii(raw.trim())
        val parsed = normalized.toDoubleOrNull() ?: return null
        return if (parsed.isFinite()) normalized else null
    }

    private fun writeZipEntry(zos: ZipOutputStream, name: String, writeBody: (java.io.Writer) -> Unit) {
        zos.putNextEntry(ZipEntry(name))
        val writer = zos.bufferedWriter(Charsets.UTF_8)
        writeBody(writer)
        writer.flush()
        zos.closeEntry()
    }

    private fun colLetters(index: Int): String {
        val sb = StringBuilder()
        var n = index + 1
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun escapeXml(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                '\n', '\r', '\t' -> append(ch)
                else -> if (ch.code >= 0x20) append(ch)
            }
        }
    }

    private fun resolveFileName(context: Context, uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val name = c.getString(0)
                    if (!name.isNullOrBlank()) return name
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')?.ifBlank { "import" } ?: "import"
    }

    /**
     * Auto-maps spreadsheet headers to MAMO BulkImportFields using normalized Arabic & English aliases.
     */
    fun autoDetectColumnMapping(headers: List<String>): Map<BulkImportField, Int?> {
        val normalizedHeaders = headers.map { normalizeHeaderKey(it) }
        val usedIndices = mutableSetOf<Int>()
        val mapping = linkedMapOf<BulkImportField, Int?>()

        // Pass 1: exact normalized match against aliases
        for (field in BulkImportField.entries) {
            val aliases = HEADER_ALIASES[field].orEmpty().map { normalizeHeaderKey(it) }
            val matchIdx = normalizedHeaders.indexOfFirst { h ->
                h.isNotBlank() && aliases.any { it == h }
            }
            if (matchIdx >= 0 && matchIdx !in usedIndices) {
                mapping[field] = matchIdx
                usedIndices.add(matchIdx)
            }
        }

        // Pass 2: partial contains match for unmapped fields
        for (field in BulkImportField.entries) {
            if (mapping.containsKey(field)) continue
            val aliases = HEADER_ALIASES[field].orEmpty().map { normalizeHeaderKey(it) }
            val matchIdx = normalizedHeaders.indexOfFirst { h ->
                h.isNotBlank() &&
                    normalizedHeaders.indexOf(h) !in usedIndices &&
                    aliases.any { alias -> alias.length >= 3 && (h.contains(alias) || alias.contains(h)) }
            }
            if (matchIdx >= 0 && matchIdx !in usedIndices) {
                mapping[field] = matchIdx
                usedIndices.add(matchIdx)
            } else {
                mapping[field] = null
            }
        }
        return mapping
    }

    fun normalizeHeaderKey(input: String): String =
        normalizeArabicNameKey(input)
            .replace('_', ' ')
            .replace('-', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()

    /**
     * Prevents duplicate items caused by minor Arabic spelling differences (أ/إ/آ→ا, ة→ه, ى→ي, ئ/ؤ, tashkeel, tatweel, Arabic digits, punctuation).
     */
    fun normalizeArabicNameKey(input: String): String {
        val asciiDigits = normalizeDigitsToAscii(input)
        return NumberFormatter.normalizeArabicForSearch(asciiDigits)
            .replace('ؤ', 'و')
            .replace('ئ', 'ي')
            .replace("\u0640", "") // Tatweel
            .replace(Regex("[\\-_./\\\\()\\[\\],،؛:]+"), " ")
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    fun normalizeDigitsToAscii(input: String): String = buildString(input.length) {
        for (ch in input) {
            when (ch) {
                in '٠'..'٩' -> append(('0'.code + (ch.code - '٠'.code)).toChar())
                in '۰'..'۹' -> append(('0'.code + (ch.code - '۰'.code)).toChar())
                '٫' -> append('.')
                '٬' -> append(',')
                else -> append(ch)
            }
        }
    }

    fun parseNumberOrNull(raw: String?): Double? {
        val cleaned = raw?.trim().orEmpty()
        if (cleaned.isEmpty()) return null
        val ascii = normalizeDigitsToAscii(cleaned)
            .replace("$", "")
            .replace("ل.س", "")
            .replace("USD", "", ignoreCase = true)
            .replace("SYP", "", ignoreCase = true)
            .replace(" ", "")
            .replace(",", "")
        return ascii.toDoubleOrNull()?.takeIf { it.isFinite() }
    }

    fun resolveHardwareCategorySpec(raw: String?): HardwareCategorySpec? {
        val clean = normalizeArabicNameKey(raw.orEmpty())
        if (clean.isBlank()) return HardwareCategorySpec.GEN
        return when {
            clean == "ele" || clean.contains("كهربا") -> HardwareCategorySpec.ELE
            clean == "san" || clean.contains("صحيه") || clean.contains("سباك") -> HardwareCategorySpec.SAN
            clean == "bld" || clean.contains("بناء") || clean.contains("اسمنت") || clean.contains("اعمار") -> HardwareCategorySpec.BLD
            clean == "gen" || clean.contains("عام") || clean.contains("خردوات") -> HardwareCategorySpec.GEN
            else -> null
        }
    }

    fun normalizeProductUnit(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        if (trimmed.isBlank()) return "قطعة"
        if (trimmed.length > 32) return null
        val clean = normalizeArabicNameKey(trimmed)
        if (clean.isBlank()) return "قطعة"
        return when (clean) {
            "قطعه", "قطعة", "pcs", "pc", "piece", "ea", "each" -> "قطعة"
            "حبه", "حبة", "unit" -> "حبة"
            "كرتون", "كرتونه", "كرتونة", "box", "carton", "ctn" -> "كرتون"
            "صندوق", "case", "crate_box" -> "صندوق"
            "سطل", "بستله", "بستلة", "جردل", "bucket", "pail" -> "سطل"
            "غالون", "جالون", "gallon", "gal" -> "غالون"
            "برميل", "براميل", "barrel", "drum" -> "برميل"
            "شوال", "شواله", "شوالة", "خيشه", "خيشة", "sack" -> "شوال"
            "دبه", "دبة", "بيدون", "جركن", "jerrycan", "canister" -> "دبة"
            "تنكه", "تنكة", "تنك", "tin", "can" -> "تنكة"
            "دسته", "دستة", "درزن", "dozen", "doz" -> "دستة"
            "طرد", "parcel", "package" -> "طرد"
            "باليت", "طبليه", "طبلية", "pallet" -> "باليت"
            "ربطه", "ربطة", "bundle" -> "ربطة"
            "ربطه صغيره", "ربطة صغيرة" -> "ربطة صغيرة"
            "حزمه", "حزمة", "bale" -> "حزمة"
            "لفه", "لفة", "coil" -> "لفة"
            "رول", "بكره", "بكرة", "roll" -> "رول"
            "متر", "م", "meter", "metre", "m" -> "متر"
            "سم", "سنتيمتر", "cm" -> "سم"
            "مم", "مليمتر", "mm" -> "مم"
            "كيلو", "كيلوغرام", "كجم", "كغ", "kg" -> "كيلو"
            "غرام", "غ", "جم", "g", "gram" -> "غرام"
            "طن", "ton", "tonne" -> "طن"
            "قنطار" -> "قنطار"
            "قفص", "سحاره", "سحارة", "crate" -> "قفص"
            "لتر", "ليتر", "ل", "liter", "litre", "l" -> "لتر"
            "مل", "مليلتر", "ml" -> "مل"
            "طقم", "اطقم", "set", "kit" -> "طقم"
            "علبه", "علبة", "pack", "pkg" -> "علبة"
            "قرص", "ديسك", "disc", "disk" -> "قرص"
            "سيخ", "قضيب", "rod", "bar" -> "سيخ"
            "لوح", "الواح", "sheet", "board" -> "لوح"
            "ماسوره", "ماسورة", "مواسير", "انبوب", "pipe" -> "ماسورة"
            "زوج", "جوز", "pair" -> "زوج"
            "بطاقه", "بطاقة", "card" -> "بطاقة"
            "عصا", "stick" -> "عصا"
            "مغلف", "ظرف", "envelope" -> "مغلف"
            "قنينه", "قنينة", "زجاجه", "زجاجة", "bottle" -> "قنينة"
            "عبوه", "عبوة", "container" -> "عبوة"
            "باكيت", "packet" -> "باكيت"
            "كيس", "bag", "pouch" -> "كيس"
            "كيس كبير", "big bag", "jumbo bag" -> "كيس كبير"
            else -> SupportedProductUnits.ALL.firstOrNull { normalizeArabicNameKey(it) == clean }
                ?: trimmed
        }
    }

    fun parseCurrencyOrNull(raw: String?): CurrencyCode? {
        val v = normalizeArabicNameKey(raw.orEmpty()).uppercase(Locale.ROOT)
        if (v.isBlank()) return null
        return when {
            v == "SYP" || v.contains("لير") || v.contains("ل س") -> CurrencyCode.SYP
            v == "USD" || v.contains("دولار") || v == "$" -> CurrencyCode.USD
            else -> null
        }
    }

    private fun trimZero(value: Double): String {
        val bd = BigDecimal.valueOf(value).stripTrailingZeros()
        return bd.toPlainString()
    }
}
