package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/** Test API đặt / huỷ vé, gồm cả tình huống thanh toán lỗi phải hoàn tác dữ liệu. */
@SpringBootTest
@AutoConfigureMockMvc
class BookingApiTest {

    @Autowired
    private MockMvc mvc;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    @Autowired
    private ObjectMapper objectMapper;

    /** Đặt vé hợp lệ: trả 201, đúng tiền, CONFIRMED, có paymentRef và trừ đúng số ghế. */
    @Test
    void datVeHopLeGhiDungDuLieu() throws Exception {
        setSeats(9, 50);

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":9,\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.customerId").value(2))
                .andExpect(jsonPath("$.showtimeId").value(9))
                .andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.totalAmount").value(160000))
                .andExpect(jsonPath("$.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentRef").isNotEmpty())
                .andExpect(jsonPath("$.createdAt").isNotEmpty());

        assertThat(seats(9)).isEqualTo(48);
    }

    /** Khách GOLD được giảm 5%, làm tròn xuống: 75.000 -> 71.250. */
    @Test
    void khachGoldDuocGiam5PhanTram() throws Exception {
        setSeats(3, 20);

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":1,\"showtimeId\":3,\"quantity\":1}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.totalAmount").value(71250))
                .andExpect(jsonPath("$.status").value("CONFIRMED"));

        assertThat(seats(3)).isEqualTo(19);
    }

    /** quantity ngoài 1..5 hoặc thiếu trường bắt buộc -> 400 VALIDATION_FAILED kèm đúng trường. */
    @Test
    void duLieuDatVeSaiTra400() throws Exception {
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":9,\"quantity\":0}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("quantity"));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":9,\"quantity\":6}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"showtimeId\":9,\"quantity\":1}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.details[0].field").value("customerId"));
    }

    /** Khách hàng hoặc suất chiếu không tồn tại -> 404 NOT_FOUND. */
    @Test
    void khachHoacSuatChieuKhongTonTaiTra404() throws Exception {
        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":999999,\"showtimeId\":9,\"quantity\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":999999,\"quantity\":1}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    /** Không đủ ghế -> 409 NOT_ENOUGH_SEATS và không thay đổi dữ liệu. */
    @Test
    void khongDuGheTra409() throws Exception {
        setSeats(10, 0);
        long confirmedBefore = bookingRepository.countByShowtimeIdAndStatus(10L, "CONFIRMED");

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":10,\"quantity\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));

        assertThat(seats(10)).isZero();
        assertThat(bookingRepository.countByShowtimeIdAndStatus(10L, "CONFIRMED")).isEqualTo(confirmedBefore);
    }

    /** Thanh toán bị từ chối (>1.000.000) -> 402 PAYMENT_FAILED, ghế giữ nguyên, không có vé mới. */
    @Test
    void thanhToanBiTuChoiThiHoanTacDuLieu() throws Exception {
        setSeats(14, 40);
        long confirmedBefore = bookingRepository.countByShowtimeIdAndStatus(14L, "CONFIRMED");

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":14,\"quantity\":5}"))
                .andExpect(status().isPaymentRequired())
                .andExpect(jsonPath("$.error").value("PAYMENT_FAILED"));

        assertThat(seats(14)).isEqualTo(40);
        assertThat(bookingRepository.countByShowtimeIdAndStatus(14L, "CONFIRMED")).isEqualTo(confirmedBefore);
    }

    /** Đặt đúng bằng số ghế còn lại được; sau đó hết ghế thì 409. */
    @Test
    void datDungBangSoGheConLai() throws Exception {
        setSeats(12, 3);

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":12,\"quantity\":3}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.quantity").value(3));

        assertThat(seats(12)).isZero();

        mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":12,\"quantity\":1}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("NOT_ENOUGH_SEATS"));
    }

    /** Huỷ vé CONFIRMED -> 200, status CANCELLED và trả lại đúng số ghế. */
    @Test
    void huyVeTraLaiGhe() throws Exception {
        setSeats(5, 40);

        MvcResult result = mvc.perform(post("/api/bookings")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"customerId\":2,\"showtimeId\":5,\"quantity\":2}"))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        long bookingId = body.get("id").asLong();
        assertThat(seats(5)).isEqualTo(38);

        mvc.perform(post("/api/bookings/" + bookingId + "/cancel"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(bookingId))
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        assertThat(seats(5)).isEqualTo(40);
    }

    /** Huỷ vé không ở trạng thái CONFIRMED -> 409 INVALID_STATE; vé không tồn tại -> 404. */
    @Test
    void huyVeSaiTrangThai() throws Exception {
        // Vé id=3 trong data.sql đang ở trạng thái CANCELLED.
        mvc.perform(post("/api/bookings/3/cancel"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("INVALID_STATE"));

        mvc.perform(post("/api/bookings/999999/cancel"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.error").value("NOT_FOUND"));
    }

    private void setSeats(long showtimeId, int seats) {
        Showtime showtime = showtimeRepository.findById(showtimeId).orElseThrow();
        showtime.setAvailableSeats(seats);
        showtimeRepository.save(showtime);
    }

    private int seats(long showtimeId) {
        return showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
    }
}
