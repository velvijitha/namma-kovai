package com.nammakovai.area;

import com.nammakovai.area.dto.AreaResponse;
import com.nammakovai.category.Section;
import com.nammakovai.common.exception.ResourceNotFoundException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class AreaService {

    private final AreaRepository areas;

    public AreaService(AreaRepository areas) {
        this.areas = areas;
    }

    public List<AreaResponse> list() {
        Map<Long, Long> counts = new HashMap<>();
        for (Object[] row : areas.countPlaces()) {
            counts.put(((Number) row[0]).longValue(), ((Number) row[1]).longValue());
        }
        return areas.findAllByOrderBySortOrder().stream()
                .map(area -> AreaResponse.from(area, counts.getOrDefault(area.getId(), 0L), null))
                .toList();
    }

    public AreaResponse get(String slug) {
        Area area = areas.findBySlug(slug)
                .orElseThrow(() -> new ResourceNotFoundException("This area is not in our list."));
        Map<Section, Long> bySection = new EnumMap<>(Section.class);
        for (Object[] row : areas.countPlacesBySection(area.getId())) {
            bySection.put(Section.valueOf((String) row[0]), ((Number) row[1]).longValue());
        }
        long total = bySection.values().stream().mapToLong(Long::longValue).sum();
        return AreaResponse.from(area, total, bySection);
    }
}
