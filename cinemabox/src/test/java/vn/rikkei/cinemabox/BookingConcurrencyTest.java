package vn.rikkei.cinemabox;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingCreateRequest;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.booking.BookingService;
import vn.rikkei.cinemabox.common.NotEnoughSeatsException;
import vn.rikkei.cinemabox.payment.PaymentFailedException;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/**
 * Test đồng thời cho API đặt vé: nhiều luồng cùng đặt một suất chiếu.
 * Kiểm tra không bán vượt ghế, available_seats không âm, và bất biến
 * "ghế ban đầu = ghế còn lại + số vé CONFIRMED mới".
 */
@SpringBootTest
class BookingConcurrencyTest {

    @Autowired
    private BookingService bookingService;

    @Autowired
    private ShowtimeRepository showtimeRepository;

    @Autowired
    private BookingRepository bookingRepository;

    /** 20 luồng tranh nhau 10 ghế: đúng 10 thành công, 10 bị 409, không bán vượt. */
    @Test
    void nhieuLuongCungDatMotSuatKhongBanVuot() throws Exception {
        long showtimeId = 13;
        int originalSeats = 10;
        int successes = 20;
        setSeats(showtimeId, originalSeats);
        long confirmedBefore = bookingRepository.countByShowtimeIdAndStatus(showtimeId, "CONFIRMED");

        List<String> results = runConcurrently(successes, () ->
                book(customerId(), showtimeId, 1));

        long ok = results.stream().filter("OK"::equals).count();
        long noSeats = results.stream().filter("NO_SEATS"::equals).count();

        assertThat(ok).isEqualTo(originalSeats);
        assertThat(noSeats).isEqualTo(successes - originalSeats);
        assertThat(seats(showtimeId)).isGreaterThanOrEqualTo(0).isZero();

        List<Booking> confirmed = bookingRepository.findByShowtimeIdAndStatus(showtimeId, "CONFIRMED");
        assertThat(confirmed).hasSize((int) (confirmedBefore + ok));
        assertThat(confirmed).allSatisfy(b -> assertThat(b.getPaymentRef()).isNotBlank());
        assertThat(originalSeats).isEqualTo(seats(showtimeId) + (confirmed.size() - confirmedBefore));
    }

    /** Đồng thời lẫn request bị thanh toán từ chối: mã kết quả và dữ liệu vẫn đúng. */
    @Test
    void nhieuLuongLanThanhToanLoiDuLieuVanDung() throws Exception {
        long showtimeId = 14;
        int originalSeats = 15;
        // Giá 300.000: 5 vé = 1.500.000 > 1.000.000 nên bị cổng từ chối; 1 vé thì thành công.
        setPrice(showtimeId, 300000L);
        setSeats(showtimeId, originalSeats);
        long confirmedBefore = bookingRepository.countByShowtimeIdAndStatus(showtimeId, "CONFIRMED");

        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            tasks.add(() -> book(customerId(), showtimeId, 1));
            tasks.add(() -> book(customerId(), showtimeId, 5));
        }
        List<String> results = runTasks(tasks);

        long ok = results.stream().filter("OK"::equals).count();
        long paymentFailed = results.stream().filter("PAYMENT_FAILED"::equals).count();

        assertThat(ok).isEqualTo(10);
        assertThat(paymentFailed).isEqualTo(10);
        assertThat(seats(showtimeId)).isGreaterThanOrEqualTo(0).isEqualTo(originalSeats - ok);

        List<Booking> confirmed = bookingRepository.findByShowtimeIdAndStatus(showtimeId, "CONFIRMED");
        assertThat(confirmed).hasSize((int) (confirmedBefore + ok));
        assertThat(confirmed).allSatisfy(b -> assertThat(b.getPaymentRef()).isNotBlank());
        assertThat(originalSeats).isEqualTo(seats(showtimeId) + (confirmed.size() - confirmedBefore));
    }

    private String book(Long customerId, long showtimeId, int quantity) {
        try {
            bookingService.create(new BookingCreateRequest(customerId, showtimeId, quantity));
            return "OK";
        } catch (NotEnoughSeatsException e) {
            return "NO_SEATS";
        } catch (PaymentFailedException e) {
            return "PAYMENT_FAILED";
        }
    }

    private Long customerId() {
        return 2L;
    }

    private List<String> runConcurrently(int count, Callable<String> task) throws Exception {
        List<Callable<String>> tasks = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            tasks.add(task);
        }
        return runTasks(tasks);
    }

    private List<String> runTasks(List<Callable<String>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch start = new CountDownLatch(1);
        List<Future<String>> futures = new ArrayList<>();
        try {
            for (Callable<String> task : tasks) {
                futures.add(pool.submit(() -> {
                    start.await();
                    return task.call();
                }));
            }
            start.countDown();
            List<String> results = new ArrayList<>();
            for (Future<String> future : futures) {
                results.add(future.get(60, TimeUnit.SECONDS));
            }
            return results;
        } finally {
            pool.shutdownNow();
        }
    }

    private void setSeats(long showtimeId, int seats) {
        Showtime showtime = showtimeRepository.findById(showtimeId).orElseThrow();
        showtime.setAvailableSeats(seats);
        showtimeRepository.save(showtime);
    }

    private void setPrice(long showtimeId, long price) {
        Showtime showtime = showtimeRepository.findById(showtimeId).orElseThrow();
        showtime.setPrice(price);
        showtimeRepository.save(showtime);
    }

    private int seats(long showtimeId) {
        return showtimeRepository.findById(showtimeId).orElseThrow().getAvailableSeats();
    }
}
