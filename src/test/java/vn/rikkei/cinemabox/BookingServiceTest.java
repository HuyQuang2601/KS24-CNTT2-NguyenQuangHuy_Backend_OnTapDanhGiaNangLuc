package vn.rikkei.cinemabox;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import vn.rikkei.cinemabox.booking.Booking;
import vn.rikkei.cinemabox.booking.BookingRepository;
import vn.rikkei.cinemabox.booking.BookingResponse;
import vn.rikkei.cinemabox.booking.BookingService;
import vn.rikkei.cinemabox.booking.CreateBookingRequest;
import vn.rikkei.cinemabox.booking.InvalidBookingStateException;
import vn.rikkei.cinemabox.booking.NotEnoughSeatsException;
import vn.rikkei.cinemabox.showtime.RoomRepository;
import vn.rikkei.cinemabox.showtime.Showtime;
import vn.rikkei.cinemabox.showtime.ShowtimeRepository;
import vn.rikkei.cinemabox.movie.MovieRepository;
import vn.rikkei.cinemabox.payment.PaymentFailedException;

@SpringBootTest
class BookingServiceTest {

    @Autowired private BookingService bookingService;
    @Autowired private BookingRepository bookingRepository;
    @Autowired private ShowtimeRepository showtimeRepository;
    @Autowired private MovieRepository movieRepository;
    @Autowired private RoomRepository roomRepository;

    private Showtime testShowtime;

    @BeforeEach
    void createIsolatedShowtime() {
        testShowtime = new Showtime();
        testShowtime.setMovie(movieRepository.findById(1L).orElseThrow());
        testShowtime.setRoom(roomRepository.findById(1L).orElseThrow());
        testShowtime.setStartTime(LocalDateTime.now().plusDays(1));
        testShowtime.setPrice(100_000L);
        testShowtime.setAvailableSeats(4);
        testShowtime = showtimeRepository.saveAndFlush(testShowtime);
    }

    @AfterEach
    void removeIsolatedShowtime() {
        bookingRepository.deleteAll(bookingRepository.findByShowtime_Id(testShowtime.getId()));
        showtimeRepository.deleteById(testShowtime.getId());
    }

    @Test
    void paymentFailureRollsBackSeatsAndDoesNotCreateBooking() {
        testShowtime.setPrice(120_000L);
        testShowtime.setAvailableSeats(10);
        showtimeRepository.saveAndFlush(testShowtime);

        assertThrows(PaymentFailedException.class,
                () -> bookingService.create(new CreateBookingRequest(2L, testShowtime.getId(), 10)));

        assertEquals(10, showtimeRepository.findById(testShowtime.getId()).orElseThrow().getAvailableSeats());
        assertEquals(0, bookingRepository.findByShowtime_Id(testShowtime.getId()).size());
    }

    @Test
    void goldCustomerGetsDiscountAndCancellationReturnsSeats() {
        BookingResponse created = bookingService.create(
                new CreateBookingRequest(1L, testShowtime.getId(), 3));
        assertEquals(270_000L, created.totalAmount());
        assertNotNull(created.paymentRef());
        assertEquals(1, showtimeRepository.findById(testShowtime.getId()).orElseThrow().getAvailableSeats());

        BookingResponse cancelled = bookingService.cancel(created.id());
        assertEquals("CANCELLED", cancelled.status());
        assertEquals(4, showtimeRepository.findById(testShowtime.getId()).orElseThrow().getAvailableSeats());
        assertThrows(InvalidBookingStateException.class, () -> bookingService.cancel(created.id()));
    }

    @Test
    void concurrentBookingsCannotSellMoreThanAvailableSeats() throws Exception {
        int requestCount = 5;
        CountDownLatch ready = new CountDownLatch(requestCount);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(requestCount);
        List<Future<Boolean>> outcomes = new ArrayList<>();
        try {
            for (int i = 0; i < requestCount; i++) {
                outcomes.add(pool.submit(() -> {
                    ready.countDown();
                    if (!start.await(5, TimeUnit.SECONDS)) {
                        throw new IllegalStateException("Timed out waiting to start concurrent booking");
                    }
                    try {
                        bookingService.create(new CreateBookingRequest(2L, testShowtime.getId(), 1));
                        return true;
                    } catch (NotEnoughSeatsException ex) {
                        return false;
                    }
                }));
            }

            if (!ready.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Booking workers did not become ready");
            }
            start.countDown();

            int accepted = 0;
            for (Future<Boolean> outcome : outcomes) {
                if (outcome.get(10, TimeUnit.SECONDS)) {
                    accepted++;
                }
            }

            assertEquals(4, accepted);
            assertEquals(0, showtimeRepository.findById(testShowtime.getId()).orElseThrow().getAvailableSeats());
            List<Booking> bookings = bookingRepository.findByShowtime_Id(testShowtime.getId());
            assertEquals(4, bookings.size());
            assertEquals(4, bookings.stream().mapToInt(Booking::getQuantity).sum());
            assertTrue(bookings.stream().allMatch(b -> "CONFIRMED".equals(b.getStatus())
                    && b.getPaymentRef() != null && !b.getPaymentRef().isBlank()));
        } finally {
            start.countDown();
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    @Test
    void concurrentBookingsMixedWithPaymentFailureKeepSeatCountsConsistent() throws Exception {
        testShowtime.setPrice(120_000L);
        testShowtime.setAvailableSeats(20);
        showtimeRepository.saveAndFlush(testShowtime);

        int validRequests = 10;
        int requestCount = validRequests + 1;
        CountDownLatch ready = new CountDownLatch(requestCount);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(requestCount);
        List<Future<String>> outcomes = new ArrayList<>();
        try {
            for (int i = 0; i < validRequests; i++) {
                outcomes.add(pool.submit(() -> submitAtOnce(ready, start, 1)));
            }
            outcomes.add(pool.submit(() -> submitAtOnce(ready, start, 10)));

            if (!ready.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("Booking workers did not become ready");
            }
            start.countDown();

            int accepted = 0;
            int paymentFailures = 0;
            for (Future<String> outcome : outcomes) {
                String result = outcome.get(15, TimeUnit.SECONDS);
                if ("CONFIRMED".equals(result)) accepted++;
                if ("PAYMENT_FAILED".equals(result)) paymentFailures++;
            }

            assertEquals(validRequests, accepted);
            assertEquals(1, paymentFailures);
            assertEquals(10, showtimeRepository.findById(testShowtime.getId()).orElseThrow().getAvailableSeats());
            List<Booking> bookings = bookingRepository.findByShowtime_Id(testShowtime.getId());
            assertEquals(validRequests, bookings.size());
            assertEquals(validRequests, bookings.stream().mapToInt(Booking::getQuantity).sum());
            assertTrue(bookings.stream().allMatch(b -> "CONFIRMED".equals(b.getStatus())
                    && b.getPaymentRef() != null && !b.getPaymentRef().isBlank()));
        } finally {
            start.countDown();
            pool.shutdownNow();
            pool.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    private String submitAtOnce(CountDownLatch ready, CountDownLatch start, int quantity) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Timed out waiting to start concurrent booking");
        }
        try {
            bookingService.create(new CreateBookingRequest(2L, testShowtime.getId(), quantity));
            return "CONFIRMED";
        } catch (PaymentFailedException ex) {
            return "PAYMENT_FAILED";
        } catch (NotEnoughSeatsException ex) {
            return "NOT_ENOUGH_SEATS";
        }
    }
}
