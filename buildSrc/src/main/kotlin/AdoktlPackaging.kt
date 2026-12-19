import org.tukaani.xz.LZMA2Options
import org.tukaani.xz.XZOutputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import javax.xml.parsers.DocumentBuilderFactory

data class ParsedVersionInfo(
    val coreVersion: String,
    val channel: String, // STABLE, BETA, ALPHA
    val preNumber: Int?,
    val displayVersion: String,
    val rawTag: String,
    val variant: String // full | base
)

object AdoktlPackaging {

    private val TAG_REGEX = Regex("""^v?(\d+\.\d+\.\d+)(?:-(alpha|beta|rc)[._-]?(\d*))?.*$""", RegexOption.IGNORE_CASE)

    fun parseVersion(rawInput: String?, variantInput: String?): ParsedVersionInfo {
        val cleaned = (rawInput ?: "").trim().removePrefix("v").removePrefix("V").ifEmpty { "0.1.1" }
        val variant = if (variantInput.equals("base", ignoreCase = true)) "base" else "full"
        val match = TAG_REGEX.matchEntire(cleaned)
        if (match == null) {
            return ParsedVersionInfo(
                coreVersion = "0.1.1",
                channel = "STABLE",
                preNumber = null,
                displayVersion = cleaned,
                rawTag = cleaned,
                variant = variant
            )
        }
        val core = match.groupValues[1]
        val suffix = match.groupValues[2].lowercase()
        val num = match.groupValues[3].toIntOrNull()
        val channel = when (suffix) {
            "alpha" -> "ALPHA"
            "beta", "rc" -> "BETA"
            else -> "STABLE"
        }
        val display = when (channel) {
            "BETA" -> if (num != null) "$core beta $num" else "$core beta"
            "ALPHA" -> if (num != null) "$core alpha $num" else "$core alpha"
            else -> core
        }
        return ParsedVersionInfo(
            coreVersion = core,
            channel = channel,
            preNumber = num,
            displayVersion = display,
            rawTag = cleaned,
            variant = variant
        )
    }

    fun parseAndroidStringsXml(xmlFile: File): LinkedHashMap<String, String> {
        val out = LinkedHashMap<String, String>()
        if (!xmlFile.isFile) return out
        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()
        val doc = builder.parse(xmlFile)
        val nodes = doc.getElementsByTagName("string")
        for (i in 0 until nodes.length) {
            val el = nodes.item(i)
            val nameAttr = el.attributes?.getNamedItem("name")?.nodeValue ?: continue
            val rawText = el.textContent ?: ""
            out[nameAttr] = unescapeAndroidString(rawText)
        }
        return out
    }

    private fun unescapeAndroidString(raw: String): String {
        val sb = StringBuilder(raw.length)
        var i = 0
        while (i < raw.length) {
            val ch = raw[i]
            if (ch == '\\' && i + 1 < raw.length) {
                when (val next = raw[i + 1]) {
                    'n' -> { sb.append('\n'); i += 2 }
                    't' -> { sb.append('\t'); i += 2 }
                    '\'', '"', '\\' -> { sb.append(next); i += 2 }
                    else -> { sb.append(next); i += 2 }
                }
            } else {
                sb.append(ch)
                i++
            }
        }
        return sb.toString()
    }

    private fun escapeKotlinString(s: String): String {
        val sb = StringBuilder(s.length + 8)
        for (ch in s) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '$' -> sb.append("\\$")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun generateBuildVersionKt(info: ParsedVersionInfo, outRoot: File) {
        val pkgDir = File(outRoot, "com/adoktl/version").apply { mkdirs() }
        val file = File(pkgDir, "BuildVersion.kt")
        val preLiteral = info.preNumber?.toString() ?: "null"
        val channelEnum = when (info.channel) {
            "BETA" -> "ReleaseChannel.BETA"
            "ALPHA" -> "ReleaseChannel.ALPHA"
            else -> "ReleaseChannel.STABLE"
        }
        val content = """
            package com.adoktl.version

            /** Generated at build time from version metadata (no hardcoded release tags). */
            object BuildVersion {
                const val CORE_VERSION: String = "${escapeKotlinString(info.coreVersion)}"
                val CHANNEL: ReleaseChannel = $channelEnum
                val PRE_NUMBER: Int? = $preLiteral
                const val DISPLAY_VERSION: String = "${escapeKotlinString(info.displayVersion)}"
                const val RAW_TAG: String = "${escapeKotlinString(info.rawTag)}"
                const val VARIANT: String = "${escapeKotlinString(info.variant)}"
                val CURRENT: AppVersionInfo = AppVersionInfo(
                    coreVersion = CORE_VERSION,
                    channel = CHANNEL,
                    preNumber = PRE_NUMBER,
                    displayVersion = DISPLAY_VERSION,
                    rawTag = RAW_TAG,
                    variant = VARIANT
                )
            }
        """.trimIndent() + "\n"
        if (!file.exists() || file.readText() != content) {
            file.writeText(content, Charsets.UTF_8)
        }
    }

    fun generateBootstrapStringsKt(bootstrapDir: File, outRoot: File) {
        val enMap = parseAndroidStringsXml(File(bootstrapDir, "values/strings.xml"))
        val zhMap = parseAndroidStringsXml(File(bootstrapDir, "values-zh-rCN/strings.xml"))

        fun formatMapEntries(map: Map<String, String>): String =
            map.entries.joinToString(",\n") { (k, v) ->
                "        \"${escapeKotlinString(k)}\" to \"${escapeKotlinString(v)}\""
            }

        val pkgDir = File(outRoot, "com/adoktl/ui/i18n").apply { mkdirs() }
        val file = File(pkgDir, "BootstrapStrings.kt")
        val content = """
            package com.adoktl.ui.i18n

            /** Minimal i18n strings compiled into both base and full binaries from shared-i18n/bootstrap. */
            object BootstrapStrings {
                val en: Map<String, String> = mapOf(
            ${formatMapEntries(enMap)}
                )

                val zhCn: Map<String, String> = mapOf(
            ${formatMapEntries(zhMap)}
                )
            }
        """.trimIndent() + "\n"
        if (!file.exists() || file.readText() != content) {
            file.writeText(content, Charsets.UTF_8)
        }
    }

    fun syncAndroidStringsRes(bootstrapDir: File, fullDir: File?, outResDir: File) {
        if (outResDir.exists()) outResDir.deleteRecursively()
        outResDir.mkdirs()

        val folders = linkedSetOf<String>()
        bootstrapDir.listFiles()?.filter { it.isDirectory && it.name.startsWith("values") }?.forEach {
            folders.add(it.name)
        }
        fullDir?.listFiles()?.filter { it.isDirectory && it.name.startsWith("values") }?.forEach {
            folders.add(it.name)
        }

        val factory = DocumentBuilderFactory.newInstance()
        val builder = factory.newDocumentBuilder()

        for (folder in folders) {
            val entries = LinkedHashMap<String, String>()
            for (srcRoot in listOfNotNull(bootstrapDir, fullDir)) {
                val xmlFile = File(srcRoot, "$folder/strings.xml")
                if (!xmlFile.isFile) continue
                val doc = builder.parse(xmlFile)
                val nodes = doc.getElementsByTagName("string")
                for (i in 0 until nodes.length) {
                    val el = nodes.item(i)
                    val nameAttr = el.attributes?.getNamedItem("name")?.nodeValue ?: continue
                    entries[nameAttr] = el.textContent ?: ""
                }
            }
            if (entries.isEmpty()) continue
            val outFolder = File(outResDir, folder).apply { mkdirs() }
            val outXml = File(outFolder, "strings.xml")
            val sb = StringBuilder()
            sb.append("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources>\n")
            for ((k, v) in entries) {
                val escapedXml = v
                    .replace("&", "&amp;")
                    .replace("<", "&lt;")
                    .replace(">", "&gt;")
                sb.append("    <string name=\"").append(k).append("\">").append(escapedXml).append("</string>\n")
            }
            sb.append("</resources>\n")
            outXml.writeText(sb.toString(), Charsets.UTF_8)
        }
    }

    fun syncUnpackedResources(
        sharedAssetsDir: File,
        fullI18nDir: File,
        versionTag: String,
        outDir: File
    ) {
        if (outDir.exists()) outDir.deleteRecursively()
        outDir.mkdirs()

        val indexEntries = ArrayList<String>()

        fun copyTree(srcRoot: File, destPrefix: String) {
            if (!srcRoot.exists()) return
            srcRoot.walkTopDown()
                .filter { it.isFile }
                .sortedBy { it.relativeTo(srcRoot).invariantSeparatorsPath }
                .forEach { f ->
                    val rel = f.relativeTo(srcRoot).invariantSeparatorsPath
                    val targetRel = "$destPrefix/$rel"
                    val dest = File(outDir, targetRel)
                    dest.parentFile?.mkdirs()
                    f.copyTo(dest, overwrite = true)
                    indexEntries.add(targetRel)
                }
        }

        copyTree(File(sharedAssetsDir, "assets"), "assets")
        copyTree(File(sharedAssetsDir, "sounds"), "sounds")
        copyTree(fullI18nDir, "i18n")

        val manifestJson = """
            {
              "format": "adoktl-resources",
              "version": "${escapeKotlinString(versionTag)}",
              "fileCount": ${indexEntries.size}
            }
        """.trimIndent() + "\n"
        File(outDir, "manifest.json").writeText(manifestJson, Charsets.UTF_8)
        File(outDir, "adoktl-resources.index").writeText(indexEntries.joinToString("\n") + "\n", Charsets.UTF_8)
    }

    fun buildAdoktlResourcePack(
        sharedAssetsDir: File,
        fullI18nDir: File,
        versionTag: String,
        outFile: File
    ) {
        outFile.parentFile?.mkdirs()
        val entries = ArrayList<Pair<String, ByteArray>>()

        fun collectDir(root: File, prefix: String) {
            if (!root.exists()) return
            root.walkTopDown()
                .filter { it.isFile }
                .sortedBy { it.relativeTo(root).invariantSeparatorsPath }
                .forEach { f ->
                    val rel = f.relativeTo(root).invariantSeparatorsPath
                    entries.add("$prefix/$rel" to f.readBytes())
                }
        }

        collectDir(File(sharedAssetsDir, "assets"), "assets")
        collectDir(File(sharedAssetsDir, "sounds"), "sounds")
        collectDir(fullI18nDir, "i18n")

        val manifestJson = """
            {
              "format": "adoktl-resources",
              "version": "${escapeKotlinString(versionTag)}",
              "fileCount": ${entries.size}
            }
        """.trimIndent().toByteArray(Charsets.UTF_8)
        entries.add(0, "manifest.json" to manifestJson)

        val tarBytes = buildUstarTar(entries)
        val tmpOut = File(outFile.parentFile, "${outFile.name}.tmp")
        FileOutputStream(tmpOut).use { fos ->
            BufferedOutputStream(fos, 64 * 1024).use { bos ->
                XZOutputStream(bos, LZMA2Options(6)).use { xzs ->
                    xzs.write(tarBytes)
                }
            }
        }
        if (outFile.exists()) outFile.delete()
        if (!tmpOut.renameTo(outFile)) {
            tmpOut.copyTo(outFile, overwrite = true)
            tmpOut.delete()
        }
    }

    private fun buildUstarTar(entries: List<Pair<String, ByteArray>>): ByteArray {
        val out = ByteArrayOutputStream(8 * 1024 * 1024)
        for ((rawPath, data) in entries) {
            val normPath = rawPath.replace('\\', '/').trimStart('/')
            val pathBytes = normPath.toByteArray(Charsets.UTF_8)
            var prefixBytes = ByteArray(0)
            var nameBytes = pathBytes
            if (pathBytes.size > 100) {
                val slash = normPath.lastIndexOf('/')
                require(slash > 0) { "Tar entry path too long: $normPath" }
                prefixBytes = normPath.substring(0, slash).toByteArray(Charsets.UTF_8)
                nameBytes = normPath.substring(slash + 1).toByteArray(Charsets.UTF_8)
                require(prefixBytes.size <= 155 && nameBytes.size <= 100) {
                    "Tar entry path exceeds USTAR limit: $normPath"
                }
            }

            val header = ByteArray(512)
            System.arraycopy(nameBytes, 0, header, 0, nameBytes.size)
            writeAscii(header, 100, "0000644\u0000")
            writeAscii(header, 108, "0000000\u0000")
            writeAscii(header, 116, "0000000\u0000")
            val sizeOctal = data.size.toLong().toString(8).padStart(11, '0') + "\u0000"
            writeAscii(header, 124, sizeOctal)
            val mtimeOctal = "00000000000\u0000"
            writeAscii(header, 136, mtimeOctal)
            for (i in 148 until 156) header[i] = ' '.code.toByte()
            header[156] = '0'.code.toByte()
            writeAscii(header, 257, "ustar\u0000")
            writeAscii(header, 263, "00")
            if (prefixBytes.isNotEmpty()) {
                System.arraycopy(prefixBytes, 0, header, 345, prefixBytes.size)
            }

            var sum = 0
            for (b in header) sum += (b.toInt() and 0xFF)
            val sumStr = sum.toString(8).padStart(6, '0') + "\u0000 "
            writeAscii(header, 148, sumStr)

            out.write(header)
            out.write(data)
            val rem = data.size % 512
            if (rem != 0) {
                out.write(ByteArray(512 - rem))
            }
        }
        out.write(ByteArray(1024))
        return out.toByteArray()
    }

    private fun writeAscii(buf: ByteArray, offset: Int, str: String) {
        val bytes = str.toByteArray(Charsets.US_ASCII)
        System.arraycopy(bytes, 0, buf, offset, bytes.size)
    }

    fun writeSelfExtractingPs1(jarFile: File, outPs1: File, versionTag: String, variant: String) {
        outPs1.parentFile?.mkdirs()
        val d = '$'
        val scriptHeader = """
            # Self-contained ADOKTL launcher ($versionTag / $variant)
            param([Parameter(ValueFromRemainingArguments = ${d}true)][string[]]${d}AppArgs)
            ${d}ErrorActionPreference = 'Stop'

            function Get-JavaMajor([string]${d}javaBin) {
                try {
                    ${d}verOut = & ${d}javaBin -version 2>&1 | Out-String
                    if (${d}verOut -match 'version\s+"(\d+)(?:\.(\d+))?') {
                        ${d}maj = [int]${d}matches[1]
                        if (${d}maj -eq 1 -and ${d}matches[2]) { return [int]${d}matches[2] }
                        return ${d}maj
                    }
                } catch {}
                return 0
            }

            function Find-Java17 {
                ${d}cmd = Get-Command java -ErrorAction SilentlyContinue
                if (${d}cmd -and (Get-JavaMajor ${d}cmd.Source) -ge 17) { return ${d}cmd.Source }
                ${d}candidates = @()
                if (${d}env:JAVA_HOME) { ${d}candidates += (Join-Path ${d}env:JAVA_HOME 'bin\java.exe') }
                foreach (${d}root in @('C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Java', 'C:\Program Files\Microsoft')) {
                    if (Test-Path ${d}root) {
                        Get-ChildItem ${d}root -Directory -ErrorAction SilentlyContinue | ForEach-Object {
                            ${d}candidates += (Join-Path ${d}_.FullName 'bin\java.exe')
                        }
                    }
                }
                foreach (${d}c in ${d}candidates) {
                    if ((Test-Path ${d}c) -and (Get-JavaMajor ${d}c) -ge 17) { return ${d}c }
                }
                return ${d}null
            }

            ${d}javaExe = Find-Java17
            if (-not ${d}javaExe) {
                Write-Host '[ADOKTL] Java 17+ was not detected on this system.' -ForegroundColor Yellow
                ${d}winget = Get-Command winget -ErrorAction SilentlyContinue
                if (${d}winget) {
                    ${d}ans = Read-Host 'Install Eclipse Temurin JDK 17 via winget now? [Y/n]'
                    if (${d}ans -eq '' -or ${d}ans -match '^[Yy]') {
                        & winget install -e --id EclipseAdoptium.Temurin.17.JDK --accept-package-agreements --accept-source-agreements
                        ${d}javaExe = Find-Java17
                    }
                }
                if (-not ${d}javaExe) {
                    Write-Host 'Please install Java 17+ from https://adoptium.net/temurin/releases/?version=17 and re-run this script.' -ForegroundColor Red
                    Start-Process 'https://adoptium.net/temurin/releases/?version=17'
                    exit 1
                }
            }

            ${d}cacheDir = Join-Path ${d}env:LOCALAPPDATA 'ADOKTL\jar-cache'
            New-Item -ItemType Directory -Force -Path ${d}cacheDir | Out-Null
            ${d}jarPath = Join-Path ${d}cacheDir 'adoktl-$versionTag-$variant.jar'
            if (-not (Test-Path ${d}jarPath) -or (Get-Item ${d}jarPath).Length -lt 1024) {
                Write-Host "[ADOKTL] Unpacking launcher JAR..."
                ${d}tmpJar = "${d}jarPath.tmp"
                ${d}reader = [System.IO.StreamReader]::new(${d}PSCommandPath, [System.Text.Encoding]::ASCII)
                ${d}fs = [System.IO.File]::Create(${d}tmpJar)
                try {
                    ${d}inPayload = ${d}false
                    while ((${d}line = ${d}reader.ReadLine()) -ne ${d}null) {
                        if (-not ${d}inPayload) {
                            if (${d}line -eq '# __ADOKTL_JAR_PAYLOAD__') { ${d}inPayload = ${d}true }
                            continue
                        }
                        if (${d}line.Length -gt 0) {
                            ${d}bytes = [System.Convert]::FromBase64String(${d}line)
                            ${d}fs.Write(${d}bytes, 0, ${d}bytes.Length)
                        }
                    }
                } finally {
                    ${d}fs.Dispose()
                    ${d}reader.Dispose()
                }
                Move-Item -Force ${d}tmpJar ${d}jarPath
            }

            & ${d}javaExe -jar ${d}jarPath @AppArgs
            exit ${d}LASTEXITCODE
            # __ADOKTL_JAR_PAYLOAD__
        """.trimIndent().replace("\r\n", "\n") + "\n"

        val outStream = BufferedOutputStream(FileOutputStream(outPs1), 64 * 1024)
        outStream.use { os ->
            os.write(scriptHeader.toByteArray(Charsets.UTF_8))
            writeBase64Wrapped(jarFile, os)
        }
    }

    fun writeSelfExtractingSh(jarFile: File, outSh: File, versionTag: String, variant: String) {
        outSh.parentFile?.mkdirs()
        val d = '$'
        val scriptHeader = """
            #!/usr/bin/env sh
            set -eu
            # Self-contained ADOKTL launcher ($versionTag / $variant)

            get_java_major() {
              ver=${d}("${d}1" -version 2>&1 | awk -F'"' '/version/ {print ${d}2; exit}')
              case "${d}ver" in
                1.*) echo "${d}ver" | cut -d. -f2 ;;
                *) echo "${d}ver" | cut -d. -f1 ;;
              esac
            }

            find_java17() {
              if [ -n "${d}{JAVA_HOME:-}" ] && [ -x "${d}JAVA_HOME/bin/java" ]; then
                m=${d}(get_java_major "${d}JAVA_HOME/bin/java" || echo 0)
                if [ "${d}{m:-0}" -ge 17 ]; then echo "${d}JAVA_HOME/bin/java"; return 0; fi
              fi
              if command -v java >/dev/null 2>&1; then
                jbin=${d}(command -v java)
                m=${d}(get_java_major "${d}jbin" || echo 0)
                if [ "${d}{m:-0}" -ge 17 ]; then echo "${d}jbin"; return 0; fi
              fi
              return 1
            }

            JAVA_BIN=${d}(find_java17 || true)
            if [ -z "${d}JAVA_BIN" ]; then
              echo "[ADOKTL] Java 17+ was not found on this system."
              if command -v apt-get >/dev/null 2>&1; then
                echo "Suggested install: sudo apt-get update && sudo apt-get install -y openjdk-17-jre"
              elif command -v dnf >/dev/null 2>&1; then
                echo "Suggested install: sudo dnf install -y java-17-openjdk"
              elif command -v pacman >/dev/null 2>&1; then
                echo "Suggested install: sudo pacman -S jre17-openjdk"
              elif command -v brew >/dev/null 2>&1; then
                echo "Suggested install: brew install --cask temurin@17"
              else
                echo "Please install Java 17+ from https://adoptium.net/temurin/releases/?version=17"
              fi
              printf "Attempt automatic installation if a supported package manager is present? [y/N] "
              read ans || ans="n"
              case "${d}ans" in
                y|Y|yes|YES)
                  if command -v apt-get >/dev/null 2>&1; then sudo apt-get update && sudo apt-get install -y openjdk-17-jre
                  elif command -v dnf >/dev/null 2>&1; then sudo dnf install -y java-17-openjdk
                  elif command -v pacman >/dev/null 2>&1; then sudo pacman -S --noconfirm jre17-openjdk
                  elif command -v brew >/dev/null 2>&1; then brew install --cask temurin@17
                  fi
                  JAVA_BIN=${d}(find_java17 || true)
                  ;;
              esac
              [ -n "${d}JAVA_BIN" ] || exit 1
            fi

            CACHE_DIR="${d}{XDG_CACHE_HOME:-${d}HOME/.cache}/adoktl"
            mkdir -p "${d}CACHE_DIR"
            JAR_FILE="${d}CACHE_DIR/adoktl-$versionTag-$variant.jar"
            if [ ! -s "${d}JAR_FILE" ]; then
              echo "[ADOKTL] Unpacking launcher JAR..."
              TMP_JAR="${d}JAR_FILE.tmp"
              if base64 --help 2>&1 | grep -q -- '-d'; then
                sed '1,/^__ADOKTL_JAR_PAYLOAD__${d}/d' "${d}0" | base64 -d > "${d}TMP_JAR"
              else
                sed '1,/^__ADOKTL_JAR_PAYLOAD__${d}/d' "${d}0" | base64 -D > "${d}TMP_JAR"
              fi
              mv "${d}TMP_JAR" "${d}JAR_FILE"
            fi

            exec "${d}JAVA_BIN" -jar "${d}JAR_FILE" "${d}@"
            exit 0
            __ADOKTL_JAR_PAYLOAD__
        """.trimIndent().replace("\r\n", "\n") + "\n"

        BufferedOutputStream(FileOutputStream(outSh), 64 * 1024).use { os ->
            os.write(scriptHeader.toByteArray(Charsets.UTF_8))
            writeBase64Wrapped(jarFile, os)
        }
        outSh.setExecutable(true, false)
    }

    private fun writeBase64Wrapped(srcFile: File, os: java.io.OutputStream) {
        val encoder = java.util.Base64.getMimeEncoder(76, byteArrayOf('\n'.code.toByte()))
        // Multiple of 3*57 = 171 bytes per read ensures clean 76-char Base64 lines with no intermediate padding
        val rawBuf = ByteArray(57 * 64)
        java.io.FileInputStream(srcFile).use { fis ->
            while (true) {
                var off = 0
                while (off < rawBuf.size) {
                    val n = fis.read(rawBuf, off, rawBuf.size - off)
                    if (n < 0) break
                    off += n
                }
                if (off == 0) break
                val slice = if (off == rawBuf.size) rawBuf else rawBuf.copyOf(off)
                os.write(encoder.encode(slice))
                os.write('\n'.code)
            }
        }
    }
}
