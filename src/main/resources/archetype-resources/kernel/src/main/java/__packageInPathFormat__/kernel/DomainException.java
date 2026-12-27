package ${package}.kernel;

/** A business rule was violated. Framework adapters may translate this to a 4xx response. */
public class DomainException extends RuntimeException {

    public DomainException(String message) {
        super(message);
    }
}
