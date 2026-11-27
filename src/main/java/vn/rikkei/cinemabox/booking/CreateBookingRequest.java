package vn.rikkei.cinemabox.booking;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateBookingRequest(
        @NotNull(message = "customerId là bắt buộc")
        @Positive(message = "customerId phải lớn hơn 0")
        Long customerId,

        @NotNull(message = "showtimeId là bắt buộc")
        @Positive(message = "showtimeId phải lớn hơn 0")
        Long showtimeId,

        @NotNull(message = "quantity là bắt buộc")
        @Positive(message = "quantity phải từ 1 đến 10")
        @Max(value = 10, message = "quantity phải từ 1 đến 10")
        Integer quantity) {
}
