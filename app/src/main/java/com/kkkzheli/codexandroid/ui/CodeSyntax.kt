// © 2026 kkkzheli — Codex for Android (kkkzheli)
package com.kkkzheli.codexandroid.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle

/**
 * Dependency-free syntax highlighter for fenced code blocks. Covers the languages Codex answers
 * in most often: Kotlin, Java, JavaScript/TypeScript, Python, C/C++/Objective-C, C#, Go, Rust,
 * Swift, Dart, Ruby, PHP, Shell, PowerShell, SQL, JSON, YAML/TOML/INI, XML/HTML, CSS, Lua, R,
 * Scala, Haskell, Dockerfile, Makefile and unified diff. Unknown languages still get strings,
 * numbers and comments highlighted.
 */
object CodeSyntax {
    private val Keyword = Color(0xFFC792EA)
    private val StringColor = Color(0xFFC3E88D)
    private val NumberColor = Color(0xFFF78C6C)
    private val CommentColor = Color(0xFF7F848E)
    private val FunctionColor = Color(0xFF82AAFF)
    private val TypeColor = Color(0xFFFFCB6B)
    private val VariableColor = Color(0xFFF07178)
    private val DiffAddColor = Color(0xFF7EE787)
    private val DiffDeleteColor = Color(0xFFFF7B72)
    private val DiffHunkColor = Color(0xFF79C0FF)

    private enum class LineComment { NONE, C_LINE, HASH, DASH }

    private data class Spec(
        val keywords: Set<String> = emptySet(),
        val lineComment: LineComment = LineComment.C_LINE,
        val blockComment: Boolean = false,
        val tripleQuotes: Boolean = false,
        val backtick: Boolean = false,
        val annotations: Boolean = false,
        val dollarVars: Boolean = false,
        val caseInsensitive: Boolean = false,
        val types: Boolean = false,
        val preprocessor: Boolean = false,
        val html: Boolean = false,
        val diff: Boolean = false,
    )

    private val COMMON_C = setOf(
        "if", "else", "for", "while", "do", "switch", "case", "default", "break", "continue",
        "return", "goto", "sizeof", "typedef", "struct", "union", "enum", "const", "static",
        "extern", "volatile", "inline", "register", "unsigned", "signed", "void",
    )

    private val KOTLIN = setOf(
        "package", "import", "class", "interface", "object", "fun", "val", "var", "if", "else",
        "when", "for", "while", "do", "return", "break", "continue", "try", "catch", "finally",
        "throw", "in", "is", "as", "null", "true", "false", "this", "super", "override", "open",
        "abstract", "sealed", "data", "enum", "companion", "private", "public", "protected",
        "internal", "suspend", "lazy", "lateinit", "init", "constructor", "by", "where",
        "typealias", "inline", "reified", "crossinline", "noinline", "vararg", "operator",
        "infix", "tailrec", "external", "annotation", "actual", "expect", "const", "out", "value",
        "get", "set", "delegate", "if", "else",
    )

    private val JAVA = COMMON_C + setOf(
        "package", "import", "class", "interface", "enum", "record", "extends", "implements",
        "public", "private", "protected", "abstract", "final", "static", "synchronized", "native",
        "transient", "strictfp", "throws", "throw", "try", "catch", "finally", "new", "this",
        "super", "instanceof", "null", "true", "false", "boolean", "byte", "char", "short", "int",
        "long", "float", "double", "var", "sealed", "permits", "non-sealed", "yield", "assert",
    )

    private val JS = setOf(
        "var", "let", "const", "function", "return", "if", "else", "for", "while", "do", "switch",
        "case", "default", "break", "continue", "new", "delete", "typeof", "instanceof", "void",
        "in", "of", "this", "class", "extends", "super", "import", "export", "from", "as",
        "default", "async", "await", "yield", "try", "catch", "finally", "throw", "null",
        "undefined", "true", "false", "interface", "type", "enum", "namespace", "declare",
        "readonly", "public", "private", "protected", "static", "get", "set", "implements",
        "keyof", "satisfies", "is", "infer", "any", "number", "string", "boolean", "never", "unknown",
    )

    private val PYTHON = setOf(
        "def", "class", "return", "if", "elif", "else", "for", "while", "break", "continue",
        "pass", "import", "from", "as", "with", "try", "except", "finally", "raise", "lambda",
        "yield", "global", "nonlocal", "assert", "del", "in", "is", "not", "and", "or", "None",
        "True", "False", "async", "await", "match", "case", "self", "cls",
    )

    private val GO = setOf(
        "package", "import", "func", "var", "const", "type", "struct", "interface", "map", "chan",
        "go", "defer", "select", "case", "default", "if", "else", "for", "range", "switch",
        "return", "break", "continue", "fallthrough", "goto", "nil", "true", "false", "make",
        "new", "len", "cap", "append", "copy", "delete", "panic", "recover", "string", "int",
        "int8", "int16", "int32", "int64", "uint", "uint8", "uint16", "uint32", "uint64",
        "float32", "float64", "bool", "byte", "rune", "error", "any",
    )

    private val RUST = setOf(
        "fn", "let", "mut", "const", "static", "struct", "enum", "trait", "impl", "for", "while",
        "loop", "if", "else", "match", "return", "break", "continue", "pub", "use", "mod",
        "crate", "super", "self", "Self", "as", "in", "ref", "move", "where", "unsafe", "extern",
        "type", "async", "await", "dyn", "true", "false", "Some", "None", "Ok", "Err", "Box",
        "Vec", "String", "Option", "Result", "usize", "isize", "bool", "char", "str",
        "macro_rules", "derive",
    )

    private val SWIFT = setOf(
        "func", "let", "var", "class", "struct", "enum", "protocol", "extension", "import", "if",
        "else", "guard", "switch", "case", "default", "for", "while", "repeat", "return", "break",
        "continue", "throw", "throws", "try", "catch", "do", "defer", "in", "as", "is", "nil",
        "true", "false", "self", "Self", "super", "init", "deinit", "public", "private",
        "fileprivate", "internal", "open", "static", "final", "override", "mutating", "async",
        "await", "some", "any", "where", "typealias", "associatedtype", "inout", "weak",
        "unowned", "lazy", "willSet", "didSet", "get", "set",
    )

    private val DART = setOf(
        "void", "var", "final", "const", "class", "abstract", "extends", "implements", "with",
        "mixin", "enum", "import", "export", "library", "part", "if", "else", "for", "while",
        "do", "switch", "case", "default", "break", "continue", "return", "try", "catch",
        "finally", "throw", "rethrow", "new", "this", "super", "null", "true", "false", "async",
        "await", "yield", "late", "required", "static", "get", "set", "factory", "operator",
        "typedef", "is", "as", "in", "Future", "Stream", "List", "Map", "Set", "String", "int",
        "double", "bool", "dynamic", "num",
    )

    private val RUBY = setOf(
        "def", "end", "class", "module", "if", "elsif", "else", "unless", "while", "until", "for",
        "in", "do", "return", "break", "next", "redo", "retry", "begin", "rescue", "ensure",
        "raise", "yield", "self", "super", "nil", "true", "false", "and", "or", "not", "then",
        "case", "when", "require", "require_relative", "attr_accessor", "attr_reader",
        "attr_writer", "lambda", "proc",
    )

    private val PHP = setOf(
        "function", "class", "interface", "trait", "extends", "implements", "public", "private",
        "protected", "static", "final", "abstract", "const", "var", "if", "else", "elseif", "for",
        "foreach", "while", "do", "switch", "case", "default", "break", "continue", "return",
        "echo", "print", "new", "clone", "try", "catch", "finally", "throw", "namespace", "use",
        "require", "include", "require_once", "include_once", "array", "null", "true", "false",
        "and", "or", "xor", "isset", "unset", "empty", "fn", "match", "readonly", "enum",
    )

    private val SHELL = setOf(
        "if", "then", "else", "elif", "fi", "for", "while", "until", "do", "done", "case", "esac",
        "function", "in", "select", "time", "return", "exit", "export", "local", "readonly",
        "declare", "typeset", "unset", "shift", "set", "source", "alias", "test", "true", "false",
        "echo", "cd", "pwd", "ls", "cat", "grep", "sed", "awk", "curl", "wget", "chmod", "mkdir",
        "rm", "cp", "mv", "sudo", "apt", "pip", "git", "python3",
    )

    private val SQL = setOf(
        "select", "from", "where", "insert", "into", "values", "update", "set", "delete",
        "create", "table", "drop", "alter", "add", "index", "view", "join", "inner", "left",
        "right", "full", "outer", "on", "as", "and", "or", "not", "null", "is", "in", "like",
        "between", "order", "by", "group", "having", "limit", "offset", "union", "all",
        "distinct", "case", "when", "then", "else", "end", "primary", "key", "foreign",
        "references", "default", "constraint", "unique", "exists", "count", "sum", "avg", "min",
        "max", "asc", "desc", "begin", "commit", "rollback", "with", "returning", "if", "replace",
        "truncate", "database",
    )

    private val CPP = COMMON_C + setOf(
        "int", "char", "float", "double", "long", "short", "bool", "true", "false", "class",
        "public", "private", "protected", "virtual", "override", "final", "namespace", "using",
        "template", "typename", "new", "delete", "try", "catch", "throw", "this", "nullptr",
        "auto", "constexpr", "decltype", "noexcept", "explicit", "friend", "mutable", "operator",
        "static_cast", "dynamic_cast", "reinterpret_cast", "const_cast", "std", "string", "vector",
        "map", "set", "size_t", "include", "define", "ifdef", "ifndef", "endif", "pragma",
    )

    private val CSHARP = COMMON_C + setOf(
        "using", "namespace", "class", "interface", "struct", "enum", "public", "private",
        "protected", "internal", "static", "readonly", "const", "virtual", "override", "abstract",
        "sealed", "async", "await", "var", "new", "null", "true", "false", "this", "base",
        "string", "int", "long", "double", "float", "bool", "decimal", "object", "byte", "char",
        "get", "set", "value", "is", "as", "in", "out", "ref", "params", "foreach", "lock", "try",
        "catch", "finally", "throw", "yield", "record", "init",
    )

    private val LUA = setOf(
        "function", "local", "end", "if", "then", "else", "elseif", "for", "while", "do",
        "repeat", "until", "return", "break", "nil", "true", "false", "and", "or", "not", "in",
        "goto",
    )

    private val R_LANG = setOf(
        "function", "if", "else", "for", "while", "repeat", "break", "next", "return", "in",
        "TRUE", "FALSE", "NULL", "NA", "Inf", "NaN", "library", "require",
    )

    private val SCALA = KOTLIN + setOf("trait", "case", "match", "sealed", "implicit", "def", "val", "var", "yield", "extends", "with")

    private val HASKELL = setOf(
        "module", "import", "where", "let", "in", "data", "type", "newtype", "class", "instance",
        "deriving", "do", "case", "of", "if", "then", "else", "infix", "infixl", "infixr",
        "foreign", "default",
    )

    private val POWERSHELL = setOf(
        "param", "function", "if", "else", "elseif", "switch", "foreach", "for", "while", "do",
        "until", "return", "break", "continue", "try", "catch", "finally", "throw", "begin",
        "process", "end", "class", "enum", "using", "true", "false", "null", "and", "or", "not",
        "in", "filter", "where", "select", "foreach-object",
    )

    private val DOCKER = setOf(
        "from", "run", "copy", "add", "cmd", "entrypoint", "workdir", "env", "arg", "expose",
        "volume", "user", "label", "healthcheck", "shell", "onbuild", "as", "stopsignal",
    )

    private val MAKEFILE = setOf(
        "ifeq", "ifneq", "ifdef", "ifndef", "else", "endif", "include", "define", "endef",
        "export", "override", "wildcard", "patsubst", "shell", "foreach", "call", "all", "clean",
    )

    private val LITERALS = setOf("true", "false", "null")

    private fun specFor(language: String): Spec {
        val lang = language.trim().lowercase().substringBefore(' ').removePrefix(".").removePrefix("{")
        return when (lang) {
            "kt", "kotlin", "kts" -> Spec(KOTLIN, blockComment = true, tripleQuotes = true, annotations = true, types = true)
            "java" -> Spec(JAVA, blockComment = true, annotations = true, types = true)
            "js", "javascript", "jsx", "mjs", "cjs", "ts", "typescript", "tsx" -> Spec(JS, blockComment = true, backtick = true, types = true)
            "py", "python", "python3" -> Spec(PYTHON, LineComment.HASH, tripleQuotes = true, annotations = true, types = true)
            "c", "h", "cpp", "c++", "cc", "cxx", "hpp", "hxx", "objc", "objective-c", "m", "mm" ->
                Spec(CPP, blockComment = true, preprocessor = true, types = true)
            "cs", "csharp", "c#" -> Spec(CSHARP, blockComment = true, types = true)
            "go", "golang" -> Spec(GO, blockComment = true, backtick = true, types = true)
            "rs", "rust" -> Spec(RUST, blockComment = true, types = true)
            "swift" -> Spec(SWIFT, blockComment = true, annotations = true, types = true)
            "dart" -> Spec(DART, blockComment = true, annotations = true, types = true)
            "rb", "ruby" -> Spec(RUBY, LineComment.HASH)
            "php" -> Spec(PHP, blockComment = true, dollarVars = true, types = true)
            "sh", "bash", "zsh", "shell", "console", "fish" -> Spec(SHELL, LineComment.HASH, dollarVars = true)
            "sql", "mysql", "postgresql", "postgres", "sqlite" -> Spec(SQL, LineComment.DASH, blockComment = true, caseInsensitive = true)
            "json" -> Spec(LITERALS, LineComment.NONE)
            "jsonc", "json5" -> Spec(LITERALS, blockComment = true)
            "yaml", "yml", "toml", "ini", "conf", "env", "properties" -> Spec(LITERALS, LineComment.HASH)
            "xml", "html", "htm", "svg", "xhtml", "vue" -> Spec(lineComment = LineComment.NONE, html = true)
            "css", "scss", "less" -> Spec(lineComment = LineComment.NONE, blockComment = true)
            "lua" -> Spec(LUA, LineComment.DASH, blockComment = true)
            "r" -> Spec(R_LANG, LineComment.HASH)
            "scala", "sc" -> Spec(SCALA, blockComment = true, annotations = true, types = true)
            "hs", "haskell" -> Spec(HASKELL, LineComment.DASH, blockComment = true)
            "ps1", "powershell", "pwsh" -> Spec(POWERSHELL, LineComment.HASH, dollarVars = true, caseInsensitive = true, blockComment = true)
            "dockerfile", "docker" -> Spec(DOCKER, LineComment.HASH, caseInsensitive = true)
            "makefile", "make", "mk" -> Spec(MAKEFILE, LineComment.HASH, dollarVars = true)
            "diff", "patch" -> Spec(lineComment = LineComment.NONE, diff = true)
            else -> Spec(emptySet(), blockComment = true)
        }
    }

    fun highlight(code: String, language: String): AnnotatedString {
        val spec = specFor(language)
        if (spec.diff) return highlightDiff(code)
        if (spec.html) return highlightMarkup(code)
        return buildAnnotatedString {
            append(code)
            val n = code.length
            var i = 0
            while (i < n) {
                val c = code[i]
                if (spec.blockComment && c == '/' && i + 1 < n && code[i + 1] == '*') {
                    val close = code.indexOf("*/", i + 2)
                    val end = if (close < 0) n else close + 2
                    addStyle(SpanStyle(color = CommentColor), i, end)
                    i = end
                    continue
                }
                val lineComment = when (spec.lineComment) {
                    LineComment.C_LINE -> c == '/' && i + 1 < n && code[i + 1] == '/'
                    LineComment.HASH -> c == '#'
                    LineComment.DASH -> c == '-' && i + 1 < n && code[i + 1] == '-'
                    LineComment.NONE -> false
                }
                if (spec.preprocessor && c == '#' && (i == 0 || code[i - 1] == '\n')) {
                    val end = code.indexOf('\n', i).let { if (it < 0) n else it }
                    addStyle(SpanStyle(color = Keyword), i, end)
                    i = end
                    continue
                }
                if (lineComment) {
                    val end = code.indexOf('\n', i).let { if (it < 0) n else it }
                    addStyle(SpanStyle(color = CommentColor), i, end)
                    i = end
                    continue
                }
                if (spec.tripleQuotes && (code.startsWith("\"\"\"", i) || code.startsWith("'''", i))) {
                    val quote = code.substring(i, i + 3)
                    val close = code.indexOf(quote, i + 3)
                    val end = if (close < 0) n else close + 3
                    addStyle(SpanStyle(color = StringColor), i, end)
                    i = end
                    continue
                }
                if (c == '"' || c == '\'' || (spec.backtick && c == '`')) {
                    val end = scanString(code, i, c, allowNewline = spec.backtick && c == '`')
                    addStyle(SpanStyle(color = StringColor), i, end)
                    i = end
                    continue
                }
                if (spec.annotations && c == '@' && i + 1 < n && (code[i + 1].isLetter() || code[i + 1] == '_')) {
                    var j = i + 1
                    while (j < n && (code[j].isLetterOrDigit() || code[j] == '_' || code[j] == '.')) j++
                    addStyle(SpanStyle(color = TypeColor), i, j)
                    i = j
                    continue
                }
                if (spec.dollarVars && c == '$' && i + 1 < n && (code[i + 1].isLetter() || code[i + 1] == '_' || code[i + 1] == '{' || code[i + 1] == '(')) {
                    var j = i + 1
                    val open = code[j]
                    if (open == '{' || open == '(') {
                        val closeChar = if (open == '{') '}' else ')'
                        val close = code.indexOf(closeChar, j)
                        j = if (close < 0) n else close + 1
                    } else {
                        while (j < n && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                    }
                    addStyle(SpanStyle(color = VariableColor), i, j)
                    i = j
                    continue
                }
                if (c.isDigit() && (i == 0 || !(code[i - 1].isLetterOrDigit() || code[i - 1] == '_'))) {
                    val end = scanNumber(code, i)
                    addStyle(SpanStyle(color = NumberColor), i, end)
                    i = end
                    continue
                }
                if (c.isLetter() || c == '_') {
                    var j = i + 1
                    while (j < n && (code[j].isLetterOrDigit() || code[j] == '_')) j++
                    val word = code.substring(i, j)
                    val lookup = if (spec.caseInsensitive) word.lowercase() else word
                    val style = when {
                        lookup in spec.keywords -> SpanStyle(color = Keyword)
                        spec.types && word.length > 1 && word[0].isUpperCase() && word.drop(1).all { it.isLetterOrDigit() || it == '_' } ->
                            SpanStyle(color = TypeColor)
                        nextNonSpace(code, j) == '(' -> SpanStyle(color = FunctionColor)
                        else -> null
                    }
                    if (style != null) addStyle(style, i, j)
                    i = j
                    continue
                }
                i++
            }
        }
    }

    private fun highlightDiff(code: String): AnnotatedString {
        val lines = code.split("\n")
        return buildAnnotatedString {
            lines.forEachIndexed { index, line ->
                val color = when {
                    line.startsWith("+++") || line.startsWith("---") || line.startsWith("diff ") || line.startsWith("index ") -> CommentColor
                    line.startsWith("@@") -> DiffHunkColor
                    line.startsWith("+") -> DiffAddColor
                    line.startsWith("-") -> DiffDeleteColor
                    else -> null
                }
                if (color != null) {
                    withStyle(SpanStyle(color = color)) { append(line) }
                } else {
                    append(line)
                }
                if (index < lines.lastIndex) append("\n")
            }
        }
    }

    private fun highlightMarkup(code: String): AnnotatedString = buildAnnotatedString {
        val n = code.length
        var i = 0
        while (i < n) {
            when {
                code.startsWith("<!--", i) -> {
                    val close = code.indexOf("-->", i + 4)
                    val end = if (close < 0) n else close + 3
                    withStyle(SpanStyle(color = CommentColor)) { append(code.substring(i, end)) }
                    i = end
                }

                code[i] == '<' -> {
                    var j = i
                    while (j < n && code[j] != '>') {
                        when {
                            code[j] == '"' || code[j] == '\'' -> {
                                val end = scanString(code, j, code[j], allowNewline = false)
                                withStyle(SpanStyle(color = StringColor)) { append(code.substring(j, end)) }
                                j = end
                            }

                            code[j].isLetter() || code[j] == '_' || code[j] == '-' -> {
                                var k = j
                                while (k < n && (code[k].isLetterOrDigit() || code[k] == '_' || code[k] == '-' || code[k] == ':' || code[k] == '.')) k++
                                val token = code.substring(j, k)
                                val isTagName = code.substring(i, j).trim().let { it == "<" || it == "</" || it == "<!" || it == "<?" }
                                val color = when {
                                    isTagName -> FunctionColor
                                    token == "true" || token == "false" || token == "null" -> Keyword
                                    else -> TypeColor
                                }
                                withStyle(SpanStyle(color = color)) { append(token) }
                                j = k
                            }

                            else -> {
                                append(code[j])
                                j++
                            }
                        }
                    }
                    if (j < n) {
                        append(code[j])
                        j++
                    }
                    i = j
                }

                else -> {
                    val next = code.indexOf('<', i).let { if (it < 0) n else it }
                    append(code.substring(i, next))
                    i = next
                }
            }
        }
    }

    private fun scanString(code: String, start: Int, quote: Char, allowNewline: Boolean): Int {
        var i = start + 1
        val n = code.length
        while (i < n) {
            val c = code[i]
            if (c == '\\') {
                i += 2
                continue
            }
            if (c == quote) return i + 1
            if (c == '\n' && !allowNewline) return i
            i++
        }
        return n
    }

    private fun scanNumber(code: String, start: Int): Int {
        val n = code.length
        var j = start
        if (code[j] == '0' && j + 1 < n && (code[j + 1] == 'x' || code[j + 1] == 'X' || code[j + 1] == 'b' || code[j + 1] == 'B' || code[j + 1] == 'o' || code[j + 1] == 'O')) {
            j += 2
            while (j < n && (code[j].isLetterOrDigit() || code[j] == '_')) j++
            return j
        }
        while (j < n && (code[j].isDigit() || code[j] == '_')) j++
        if (j < n && code[j] == '.' && j + 1 < n && code[j + 1].isDigit()) {
            j++
            while (j < n && (code[j].isDigit() || code[j] == '_')) j++
        }
        if (j < n && (code[j] == 'e' || code[j] == 'E') && j + 1 < n && (code[j + 1].isDigit() || ((code[j + 1] == '+' || code[j + 1] == '-') && j + 2 < n && code[j + 2].isDigit()))) {
            j += if (code[j + 1] == '+' || code[j + 1] == '-') 2 else 1
            while (j < n && code[j].isDigit()) j++
        }
        while (j < n && (code[j].isLetter() || code[j] == '_')) j++
        return j
    }

    private fun nextNonSpace(code: String, from: Int): Char {
        var i = from
        val n = code.length
        while (i < n && (code[i] == ' ' || code[i] == '\t')) i++
        return if (i < n) code[i] else '\u0000'
    }
}
