package expo.modules.kaineticextractor.engine

data class PoTokenResult(
    val playerRequestPoToken: String,
    val streamingDataPoToken: String
)

class PoTokenException(message: String) : Exception(message)
class BadWebViewException(message: String) : Exception(message)

data class SigInfo(val funcName: String, val body: String)
data class NFuncInfo(val funcName: String, val body: String)
data class AnalysisResult(val sigInfo: SigInfo, val nFuncInfo: NFuncInfo)
