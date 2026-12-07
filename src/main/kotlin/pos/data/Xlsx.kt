package pos.data

import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * كتابة ملف Excel (.xlsx) من غير أي مكتبة خارجية.
 * ملف xlsx أصله زيب فيه شيتات XML — بنكتبهم بنفسنا عشان البرنامج يفضل شغال أوفلاين ومن غير أي تحميل زيادة.
 * كل شيت بيتكتب من اليمين للشمال (rightToLeft) عشان العناوين العربية تبدأ من اليمين.
 */
class Xlsx {
    private class Sheet(val name: String, val widths: List<Double>) {
        val rows = StringBuilder()
        var n = 0
    }

    private val sheets = mutableListOf<Sheet>()

    fun sheet(name: String, widths: List<Double>) { sheets += Sheet(name, widths) }

    /** بصمة كل الشيتات وكل الخلايا — للمقارنة قبل/بعد أي تغيير (زي نوع النشاط) */
    fun signature(): String = sheets.joinToString("\n---\n") { s -> s.name + "\n" + s.rows.toString() }

    private fun col(i: Int): String {
        var n = i
        val s = StringBuilder()
        while (n > 0) { val m = (n - 1) % 26; s.insert(0, ('A' + m)); n = (n - 1) / 26 }
        return s.toString()
    }

    private fun esc(s: String): String = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun num(v: Double): String {
        val b = java.math.BigDecimal(v).setScale(2, java.math.RoundingMode.HALF_UP)
        return b.toPlainString()
    }

    /** صف عناوين (بيتثبت فوق) */
    fun head(vararg cells: String) = writeRow(arrayOf<Any?>(*cells), true)

    fun row(vararg cells: Any?) = writeRow(arrayOf<Any?>(*cells), false)

    private fun writeRow(cells: Array<Any?>, header: Boolean) {
        val sh = sheets.last()
        sh.n++
        val sb = StringBuilder()
        sb.append("<row r=\"").append(sh.n).append("\"").append(if (header) " ht=\"24\" customHeight=\"1\"" else "").append(">")
        cells.forEachIndexed { i, v ->
            val ref = col(i + 1) + sh.n
            when (v) {
                null -> {}
                is Int -> sb.append("<c r=\"$ref\"><v>$v</v></c>")
                is Long -> sb.append("<c r=\"$ref\"><v>$v</v></c>")
                is Double -> if (v.isFinite()) sb.append("<c r=\"$ref\" s=\"2\"><v>${num(v)}</v></c>")
                is Boolean -> sb.append(str(ref, if (v) "نعم" else "لا", header))
                else -> sb.append(str(ref, v.toString(), header))
            }
        }
        sb.append("</row>")
        sh.rows.append(sb)
    }

    private fun str(ref: String, text: String, header: Boolean): String =
        "<c r=\"$ref\" s=\"${if (header) 1 else 0}\" t=\"inlineStr\"><is><t xml:space=\"preserve\">${esc(text)}</t></is></c>"

    fun save(file: File) {
        file.parentFile?.mkdirs()
        ZipOutputStream(file.outputStream().buffered()).use { z ->
            fun put(name: String, body: String) {
                z.putNextEntry(ZipEntry(name))
                z.write(body.toByteArray(Charsets.UTF_8))
                z.closeEntry()
            }
            val n = sheets.size
            val types = StringBuilder()
            types.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
            types.append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
            types.append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
            types.append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
            types.append("<Override PartName=\"/xl/workbook.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml\"/>")
            types.append("<Override PartName=\"/xl/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml\"/>")
            for (i in 1..n) types.append("<Override PartName=\"/xl/worksheets/sheet$i.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>")
            types.append("</Types>")
            put("[Content_Types].xml", types.toString())

            put("_rels/.rels", "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\"><Relationship Id=\"rId1\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument\" Target=\"xl/workbook.xml\"/></Relationships>")

            val wb = StringBuilder()
            wb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
            wb.append("<workbook xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\" xmlns:r=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships\"><sheets>")
            sheets.forEachIndexed { i, s -> wb.append("<sheet name=\"${esc(s.name.take(31))}\" sheetId=\"${i + 1}\" r:id=\"rId${i + 1}\"/>") }
            wb.append("</sheets></workbook>")
            put("xl/workbook.xml", wb.toString())

            val rels = StringBuilder()
            rels.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?><Relationships xmlns=\"http://schemas.openxmlformats.org/package/2006/relationships\">")
            for (i in 1..n) rels.append("<Relationship Id=\"rId$i\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet$i.xml\"/>")
            rels.append("<Relationship Id=\"rId${n + 1}\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>")
            rels.append("</Relationships>")
            put("xl/_rels/workbook.xml.rels", rels.toString())

            put("xl/styles.xml",
                "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
                    "<styleSheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">" +
                    "<fonts count=\"2\"><font><sz val=\"11\"/><name val=\"Calibri\"/></font><font><b/><sz val=\"11\"/><color rgb=\"FFFFFFFF\"/><name val=\"Calibri\"/></font></fonts>" +
                    "<fills count=\"3\"><fill><patternFill patternType=\"none\"/></fill><fill><patternFill patternType=\"gray125\"/></fill>" +
                    "<fill><patternFill patternType=\"solid\"><fgColor rgb=\"FF1F6F5C\"/><bgColor indexed=\"64\"/></patternFill></fill></fills>" +
                    "<borders count=\"1\"><border/></borders>" +
                    "<cellStyleXfs count=\"1\"><xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\"/></cellStyleXfs>" +
                    "<cellXfs count=\"3\">" +
                    "<xf numFmtId=\"0\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\"/>" +
                    "<xf numFmtId=\"0\" fontId=\"1\" fillId=\"2\" borderId=\"0\" xfId=\"0\" applyFont=\"1\" applyFill=\"1\" applyAlignment=\"1\"><alignment horizontal=\"right\" vertical=\"center\"/></xf>" +
                    "<xf numFmtId=\"4\" fontId=\"0\" fillId=\"0\" borderId=\"0\" xfId=\"0\" applyNumberFormat=\"1\"/>" +
                    "</cellXfs>" +
                    "<cellStyles count=\"1\"><cellStyle name=\"Normal\" xfId=\"0\" builtinId=\"0\"/></cellStyles></styleSheet>")

            sheets.forEachIndexed { idx, s ->
                val sb = StringBuilder()
                sb.append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
                sb.append("<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">")
                sb.append("<sheetViews><sheetView rightToLeft=\"1\" workbookViewId=\"0\">")
                if (s.n > 0) sb.append("<pane ySplit=\"1\" topLeftCell=\"A2\" activePane=\"bottomLeft\" state=\"frozen\"/>")
                sb.append("</sheetView></sheetViews>")
                sb.append("<sheetFormatPr defaultRowHeight=\"16\"/>")
                if (s.widths.isNotEmpty()) {
                    sb.append("<cols>")
                    s.widths.forEachIndexed { i, w -> sb.append("<col min=\"${i + 1}\" max=\"${i + 1}\" width=\"$w\" customWidth=\"1\"/>") }
                    sb.append("</cols>")
                }
                sb.append("<sheetData>").append(s.rows).append("</sheetData></worksheet>")
                put("xl/worksheets/sheet${idx + 1}.xml", sb.toString())
            }
        }
    }
}
