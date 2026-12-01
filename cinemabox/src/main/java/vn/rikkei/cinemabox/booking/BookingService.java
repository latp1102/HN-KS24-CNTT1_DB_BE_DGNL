package vn.rikkei.cinemabox.booking;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.InvalidStateException;
import vn.rikkei.cinemabox.common.NotEnoughSeatsException;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.customer.Customer;
import vn.rikkei.cinemabox.customer.CustomerRepository;
import vn.rikkei.cinemabox.payment.PaymentGateway;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;

/**
 * Nghiệp vụ đặt / huỷ vé.
 *
 * <p>Chống bán vượt ghế bằng khoá bi quan (PESSIMISTIC_WRITE) trên dòng suất chiếu:
 * mọi giao dịch đặt vé cùng một suất được tuần tự hoá, nên phần đọc-và-trừ ghế là nguyên tử.
 * Nhờ giữ khoá suốt quá trình gọi cổng thanh toán, khi thanh toán lỗi thì ném
 * PaymentFailedException và toàn bộ giao dịch rollback (không đổi ghế, không lưu vé).</p>
 */
@Service
public class BookingService {

    private static final String GOLD = "GOLD";
    private static final String CONFIRMED = "CONFIRMED";
    private static final String CANCELLED = "CANCELLED";
    private static final int GOLD_DISCOUNT_PERCENT = 5;

    private final BookingRepository bookingRepository;
    private final CustomerRepository customerRepository;
    private final ShowtimeRepository showtimeRepository;
    private final PaymentGateway paymentGateway;

    public BookingService(BookingRepository bookingRepository,
                          CustomerRepository customerRepository,
                          ShowtimeRepository showtimeRepository,
                          PaymentGateway paymentGateway) {
        this.bookingRepository = bookingRepository;
        this.customerRepository = customerRepository;
        this.showtimeRepository = showtimeRepository;
        this.paymentGateway = paymentGateway;
    }

    @Transactional
    public BookingResponse create(BookingCreateRequest request) {
        Customer customer = customerRepository.findById(request.customerId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy khách hàng id=" + request.customerId()));

        Showtime showtime = showtimeRepository.findByIdForUpdate(request.showtimeId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy suất chiếu id=" + request.showtimeId()));

        int quantity = request.quantity();
        if (showtime.getAvailableSeats() < quantity) {
            throw new NotEnoughSeatsException("Suất chiếu id=" + showtime.getId()
                    + " chỉ còn " + showtime.getAvailableSeats() + " ghế, không đủ " + quantity + " vé");
        }

        long totalAmount = calculateTotal(showtime.getPrice(), quantity, customer.getMemberLevel());

        // Gọi thanh toán trong lúc đang giữ khoá. Nếu bị từ chối, exception lan ra ngoài
        // và transaction rollback: số ghế giữ nguyên, không có vé CONFIRMED nào được lưu.
        String paymentRef = paymentGateway.charge(customer.getId(), totalAmount);

        showtime.setAvailableSeats(showtime.getAvailableSeats() - quantity);

        Booking booking = new Booking();
        booking.setCustomer(customer);
        booking.setShowtime(showtime);
        booking.setQuantity(quantity);
        booking.setTotalAmount(totalAmount);
        booking.setStatus(CONFIRMED);
        booking.setPaymentRef(paymentRef);
        Booking saved = bookingRepository.save(booking);
        return BookingResponse.from(saved);
    }

    @Transactional
    public BookingResponse cancel(Long id) {
        Booking booking = bookingRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy vé id=" + id));

        if (!CONFIRMED.equals(booking.getStatus())) {
            throw new InvalidStateException("Vé id=" + id + " không ở trạng thái CONFIRMED");
        }

        Showtime showtime = showtimeRepository.findByIdForUpdate(booking.getShowtime().getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Không tìm thấy suất chiếu id=" + booking.getShowtime().getId()));

        showtime.setAvailableSeats(showtime.getAvailableSeats() + booking.getQuantity());
        booking.setStatus(CANCELLED);
        return BookingResponse.from(booking);
    }

    /** Tổng tiền = giá vé × số vé; khách GOLD giảm 5% (làm tròn xuống tới đồng). */
    static long calculateTotal(long unitPrice, int quantity, String memberLevel) {
        long total = unitPrice * quantity;
        if (GOLD.equals(memberLevel)) {
            total = total * (100 - GOLD_DISCOUNT_PERCENT) / 100;
        }
        return total;
    }
}
