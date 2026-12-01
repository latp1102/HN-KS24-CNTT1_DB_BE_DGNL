package vn.rikkei.cinemabox.booking;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/** Body của POST /api/bookings. Kiểm tra dữ liệu bằng Bean Validation. */
public record BookingCreateRequest(

        @NotNull(message = "customerId không được rỗng")
        Long customerId,

        @NotNull(message = "showtimeId không được rỗng")
        Long showtimeId,

        @NotNull(message = "quantity không được rỗng")
        @Min(value = 1, message = "quantity phải từ 1 đến 5")
        @Max(value = 5, message = "quantity phải từ 1 đến 5")
        Integer quantity) {
}
