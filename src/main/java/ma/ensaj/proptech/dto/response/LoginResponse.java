package ma.ensaj.proptech.dto.response;

public record LoginResponse(

	//token of jwt to client
    String accessToken,
    String tokenType,
    long expiresIn

) {}