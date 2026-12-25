package map

data class LoginRequest(
    val userName: String,
    val idCard: String,
    val userPhone: String
)