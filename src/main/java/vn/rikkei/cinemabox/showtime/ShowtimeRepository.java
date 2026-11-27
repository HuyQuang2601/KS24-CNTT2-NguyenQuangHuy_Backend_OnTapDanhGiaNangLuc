package vn.rikkei.cinemabox.showtime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ShowtimeRepository extends JpaRepository<Showtime, Long> {

    @Query("select s from Showtime s join fetch s.movie join fetch s.room where s.id = :id")
    java.util.Optional<Showtime> findDetailedById(@Param("id") Long id);
}
