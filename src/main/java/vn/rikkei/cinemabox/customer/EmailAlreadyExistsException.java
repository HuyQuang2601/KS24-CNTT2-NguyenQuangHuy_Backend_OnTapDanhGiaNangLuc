package vn.rikkei.cinemabox.customer;

public class EmailAlreadyExistsException extends RuntimeException {

    public EmailAlreadyExistsException(String email) {
        super("Email đã tồn tại: " + email);
    }
}
