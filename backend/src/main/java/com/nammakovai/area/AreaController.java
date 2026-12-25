package com.nammakovai.area;

import com.nammakovai.area.dto.AreaResponse;
import com.nammakovai.common.cache.PublicCache;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.core.type.TypeReference;

@RestController
@RequestMapping("/api/v1/areas")
@Tag(name = "Areas")
public class AreaController {

    private static final TypeReference<List<AreaResponse>> AREAS = new TypeReference<>() {
    };
    private static final TypeReference<AreaResponse> AREA = new TypeReference<>() {
    };

    private final AreaService areaService;
    private final PublicCache cache;

    public AreaController(AreaService areaService, PublicCache cache) {
        this.areaService = areaService;
        this.cache = cache;
    }

    @GetMapping
    @Operation(summary = "List the neighbourhoods, with how many places each has")
    public List<AreaResponse> list() {
        return cache.get("areas", "all", AREAS, areaService::list);
    }

    @GetMapping("/{slug}")
    @Operation(summary = "One neighbourhood, with its number of places per section")
    public AreaResponse get(@PathVariable String slug) {
        return cache.get("area", slug, AREA, () -> areaService.get(slug));
    }
}
