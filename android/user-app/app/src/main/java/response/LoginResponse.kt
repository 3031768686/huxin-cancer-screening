package response

data class LoginResponse(
    val code: Int,
    val message: String,
    val data: Any? = null
)