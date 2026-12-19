package ma.emsi.energytwin.forecast.repository;

import ma.emsi.energytwin.forecast.entity.Forecast;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface ForecastRepository extends JpaRepository<Forecast, UUID> {

    Page<Forecast> findByBuildingIdAndPredictionForBetweenOrderByPredictionForDesc(
            Long buildingId, LocalDateTime from, LocalDateTime to, Pageable pageable);

    List<Forecast> findByBuildingIdAndActualValueIsNullAndPredictionForBetween(
            Long buildingId, LocalDateTime from, LocalDateTime to);

    List<Forecast> findByBuildingIdAndActualValueIsNotNullOrderByPredictionForDesc(Long buildingId, Pageable pageable);
}
