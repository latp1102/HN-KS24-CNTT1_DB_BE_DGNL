package vn.rikkei.cinemabox.customer;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.BadRequestException;
import vn.rikkei.cinemabox.common.ConflictException;
import vn.rikkei.cinemabox.common.PageResponse;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;

@Service
@Transactional(readOnly = true)
public class CustomerService {

    private static final String DEFAULT_LEVEL = "STANDARD";

    private final CustomerRepository customerRepository;

    public CustomerService(CustomerRepository customerRepository) {
        this.customerRepository = customerRepository;
    }

    @Transactional
    public CustomerResponse create(CustomerCreateRequest request) {
        if (customerRepository.existsByEmail(request.email())) {
            throw new ConflictException("Email đã tồn tại: " + request.email());
        }
        Customer customer = new Customer();
        customer.setFullName(request.fullName());
        customer.setEmail(request.email());
        customer.setPhone(request.phone());
        customer.setMemberLevel(request.memberLevel() == null ? DEFAULT_LEVEL : request.memberLevel());
        Customer saved = customerRepository.save(customer);
        return CustomerResponse.from(saved);
    }

    public CustomerResponse getById(Long id) {
        Customer customer = customerRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Không tìm thấy khách hàng id=" + id));
        return CustomerResponse.from(customer);
    }

    public PageResponse<CustomerResponse> list(int page, int size, String memberLevel) {
        if (page < 0) {
            throw new BadRequestException("page phải lớn hơn hoặc bằng 0");
        }
        if (size < 1 || size > 25) {
            throw new BadRequestException("size phải nằm trong khoảng 1 đến 25");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by("id").ascending());

        Page<Customer> result;
        if (memberLevel == null) {
            result = customerRepository.findAll(pageable);
        } else {
            if (!DEFAULT_LEVEL.equals(memberLevel) && !"GOLD".equals(memberLevel)) {
                throw new BadRequestException("memberLevel chỉ nhận STANDARD hoặc GOLD");
            }
            result = customerRepository.findByMemberLevel(memberLevel, pageable);
        }
        return PageResponse.from(result.map(CustomerResponse::from));
    }
}
