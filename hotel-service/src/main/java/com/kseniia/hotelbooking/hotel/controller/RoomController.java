package com.kseniia.hotelbooking.hotel.controller;

import com.kseniia.hotelbooking.hotel.dto.ConfirmRoomAvailabilityRequest;
import com.kseniia.hotelbooking.hotel.dto.CreateRoomRequest;
import com.kseniia.hotelbooking.hotel.dto.ReleaseRoomRequest;
import com.kseniia.hotelbooking.hotel.dto.RoomPageResponse;
import com.kseniia.hotelbooking.hotel.dto.RoomResponse;
import com.kseniia.hotelbooking.hotel.dto.RoomStatisticsResponse;
import com.kseniia.hotelbooking.hotel.dto.UpdateRoomRequest;
import com.kseniia.hotelbooking.hotel.service.RoomService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import jakarta.validation.Valid;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.springframework.http.HttpStatus.BAD_REQUEST;

@RestController
@RequestMapping("/api/rooms")
public class RoomController {

    private final RoomService roomService;

    public RoomController(RoomService roomService) {
        this.roomService = roomService;
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Создание номера",
            description = "Добавляет номер в существующий отель. Доступно только администратору."
    )
    public ResponseEntity<RoomResponse> createRoom(@Valid @RequestBody CreateRoomRequest request) {
        RoomResponse room = roomService.createRoom(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(room);
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @Operation(
            summary = "Список доступных номеров",
            description = "Возвращает страницу номеров, которые разрешено предлагать для нового бронирования. Сортировка: id ASC.",
            responses = @ApiResponse(
                    responseCode = "200",
                    description = "Available room page",
                    content = @Content(
                            mediaType = "application/json",
                            schema = @Schema(implementation = RoomPageResponse.class)
                    )
            )
    )
    public RoomPageResponse getAvailableRooms(
            @Parameter(
                    description = "Zero-based page index",
                    schema = @Schema(defaultValue = "0", minimum = "0")
            )
            @RequestParam(defaultValue = "0") int page,
            @Parameter(
                    description = "Number of rooms per page",
                    schema = @Schema(defaultValue = "20", minimum = "1", maximum = "100")
            )
            @RequestParam(defaultValue = "20") int size
    ) {
        if (page < 0) {
            throw new ResponseStatusException(BAD_REQUEST, "Page must be greater than or equal to 0");
        }
        if (size < 1 || size > 100) {
            throw new ResponseStatusException(BAD_REQUEST, "Size must be between 1 and 100");
        }
        return roomService.getAvailableRooms(PageRequest.of(page, size, Sort.by("id").ascending()));
    }

    @GetMapping("/statistics")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Статистика загрузки номеров",
            description = "Возвращает администратору агрегаты загрузки и номера, отсортированные по счётчику бронирований."
    )
    public RoomStatisticsResponse getRoomStatistics(
            @RequestParam(required = false) Long hotelId,
            @RequestParam(required = false) Boolean available,
            @RequestParam(defaultValue = "desc") String sort
    ) {
        return roomService.getStatistics(hotelId, available, sort);
    }

    @GetMapping("/recommend")
    @PreAuthorize("hasAnyRole('USER', 'ADMIN')")
    @Operation(
            summary = "Рекомендованные номера",
            description = "Возвращает доступные номера, начиная с тех, которые бронировали реже всего."
    )
    public List<RoomResponse> getRecommendedRooms() {
        return roomService.getRecommendedRooms();
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Обновление номера",
            description = "Полностью обновляет отель, обозначение и доступность номера. Счётчик бронирований не изменяется."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Номер обновлён"),
            @ApiResponse(responseCode = "404", description = "Номер или отель не найден")
    })
    public RoomResponse updateRoom(
            @PathVariable Long id,
            @Valid @RequestBody UpdateRoomRequest request
    ) {
        return roomService.updateRoom(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(
            summary = "Удаление номера",
            description = "Удаляет номер, если для него нет активного удержания."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Номер удалён"),
            @ApiResponse(responseCode = "404", description = "Номер не найден"),
            @ApiResponse(responseCode = "409", description = "Для номера существует активное удержание")
    })
    public void deleteRoom(@PathVariable Long id) {
        roomService.deleteRoom(id);
    }

    @PostMapping("/{id}/confirm-availability")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('SERVICE')")
    @Operation(
            summary = "Подтверждение доступности номера",
            description = "Внутренний вызов Booking Service: проверяет даты и закрепляет номер за bookingId."
    )
    public void confirmAvailability(
            @PathVariable Long id,
            @Valid @RequestBody ConfirmRoomAvailabilityRequest request
    ) {
        roomService.confirmAvailability(id, request);
    }

    @PostMapping("/{id}/release")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('SERVICE')")
    @Operation(
            summary = "Освобождение номера",
            description = "Внутренний вызов Booking Service: снимает закрепление номера для указанного bookingId."
    )
    public void release(
            @PathVariable Long id,
            @Valid @RequestBody ReleaseRoomRequest request
    ) {
        roomService.release(id, request);
    }
}
