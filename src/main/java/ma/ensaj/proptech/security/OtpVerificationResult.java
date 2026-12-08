package ma.ensaj.proptech.security;

public enum OtpVerificationResult {

    SUCCESS,

    INVALID_CONTEXT,

    ALREADY_USED,

    EXPIRED,

    MAX_ATTEMPTS_REACHED,

    INVALID_CODE

}