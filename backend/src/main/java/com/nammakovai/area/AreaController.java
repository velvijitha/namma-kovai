package com.nammakovai.area;

import com.nammakovai.area.dto.AreaResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/areas")
@Tag(name = "Areas")
public class AreaController {

    private final AreaService areaService;

    public AreaController(AreaService areaService) {
        this.areaService = areaService;
    }

    @GetMapping
    @Operation(summary = "List the neighbourhoods, with how many places each has")
    public List<AreaResponse> list() {
        return areaService.list();
    }

    @GetMapping("/{slug}")
    @Operation(summary = "One neighbourhood, with its number of places per section")
    public AreaResponse get(@PathVariable String slug) {
        return areaService.get(slug);
    }
}
