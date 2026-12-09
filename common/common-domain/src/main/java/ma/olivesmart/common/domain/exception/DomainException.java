package ma.olivesmart.common.domain.exception;

/**
 * Exception metier transportant un code stable et exploitable par le handler HTTP
 * (traduite en problem+json RFC 7807).
 */
public class DomainException extends RuntimeException {

    private final String code;

    public DomainException(String code, String message) {
        super(message);
        this.code = code;
    }

    public DomainException(String code, String message, Throwable cause) {
        super(message, cause);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
