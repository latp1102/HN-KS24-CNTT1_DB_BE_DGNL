package vn.rikkei.cinemabox.common;

/** Ném ra khi vé không ở trạng thái cho phép thực hiện thao tác. GlobalExceptionHandler chuyển thành 409 INVALID_STATE. */
public class InvalidStateException extends RuntimeException {

    public InvalidStateException(String message) {
        super(message);
    }
}
