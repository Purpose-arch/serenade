package dev.purpose.serenade.engine

import org.json.JSONArray
import org.json.JSONObject

/**
 * Enforces safe JSON escaping for every string/list passed into `WebView.evaluateJavascript`.
 */
object EvaluateJsEscaper {
    fun quoteString(value: String): String = JSONObject.quote(value)

    fun quoteStringList(values: Collection<String>): String =
        JSONArray(values.toList()).toString()

    fun buildCall(functionName: String, vararg args: String): String {
        val safeName = functionName.trim()
        require(SAFE_FN_REGEX.matches(safeName)) { "Unsafe JS function name: $safeName" }
        val encodedArgs = args.joinToString(",") { quoteString(it) }
        return "if(typeof $safeName==='function'){$safeName($encodedArgs);}"
    }

    private val SAFE_FN_REGEX = Regex("""^[a-zA-Z_$][a-zA-Z0-9_.$]*$""")
}
