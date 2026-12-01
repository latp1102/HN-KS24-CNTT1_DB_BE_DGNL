package vn.rikkei.cinemabox.showtime;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.rikkei.cinemabox.common.ResourceNotFoundException;
import vn.rikkei.cinemabox.movie.MovieRepository;

/** Tầng service cho suất chiếu: đọc trong transaction và chuyển sang DTO. */
@Service
@Transactional(readOnly = true)
public class ShowtimeService {

    private final ShowtimeRepository showtimeRepository;
    private final MovieRepository movieRepository;

    public ShowtimeService(ShowtimeRepository showtimeRepository, MovieRepository movieRepository) {
        this.showtimeRepository = showtimeRepository;
        this.movieRepository = movieRepository;
    }

    public List<ShowtimeResponse> listByMovie(Long movieId) {
        if (!movieRepository.existsById(movieId)) {
            throw new ResourceNotFoundException("Không tìm thấy phim id=" + movieId);
        }
        return showtimeRepository.findByMovieIdOrderByStartTimeAsc(movieId)
                .stream()
                .map(ShowtimeResponse::from)
                .toList();
    }
}
