package vn.rikkei.cinemabox.customer;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Body tạo khách hàng. Kiểm tra dữ liệu bằng Bean Validation. */
public record CustomerCreateRequest(

        @NotBlank(message = "fullName không được rỗng")
        @Size(max = 100, message = "fullName tối đa 100 ký tự")
        String fullName,

        @NotBlank(message = "email không được rỗng")
        @Email(message = "email không đúng định dạng")
        @Size(max = 150, message = "email tối đa 150 ký tự")
        String email,

        @Pattern(regexp = "^(03|05|07|08|09)\\d{8}$",
                message = "phone phải gồm đúng 10 chữ số và bắt đầu bằng 03, 05, 07, 08 hoặc 09")
        String phone,

        @Pattern(regexp = "STANDARD|GOLD", message = "memberLevel chỉ nhận STANDARD hoặc GOLD")
        String memberLevel) {
}
