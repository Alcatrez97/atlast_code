package com.vi.atlas.workflow.journeyviewer.api;

import com.vi.atlas.workflow.journeyviewer.config.model.JourneyConfiguration;
import com.vi.atlas.workflow.journeyviewer.config.service.JourneyConfigService;
import com.vi.atlas.workflow.journeyviewer.runtime.JourneyExplorerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/journeys")
@CrossOrigin(origins = "*")
@Tag(name = "Journey Explorer API", description = "Read-only investigation APIs for searching root records, timelines, grids, and payloads")
public class JourneyExplorerController {

    private final JourneyExplorerService explorerService;
    private final JourneyConfigService configService;

    @Autowired
    public JourneyExplorerController(JourneyExplorerService explorerService,
                                   JourneyConfigService configService) {
        this.explorerService = explorerService;
        this.configService = configService;
    }

    @GetMapping
    @Operation(summary = "List active journeys available for exploration")
    public List<Map<String, Object>> listActiveJourneys() {
        return configService.listAll().stream()
                .filter(j -> Boolean.TRUE.equals(j.get("isActive")))
                .toList();
    }

    @GetMapping("/{journeyCode}/search-fields")
    @Operation(summary = "Return permitted root search fields for a journey")
    public ResponseEntity<?> getSearchFields(@PathVariable String journeyCode) {
        try {
            List<JourneyConfiguration.SearchFieldConfig> fields = explorerService.getSearchFields(journeyCode);
            return ResponseEntity.ok(fields);
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/{journeyCode}/search")
    @Operation(summary = "Search root records using a configured root search field")
    public ResponseEntity<?> searchRoot(@PathVariable String journeyCode,
                                        @RequestBody RootSearchRequest request) {
        try {
            return ResponseEntity.ok(explorerService.searchRoot(
                    journeyCode,
                    request.field(),
                    request.operator(),
                    request.value(),
                    request.page() != null ? request.page() : 0,
                    request.pageSize() != null ? request.pageSize() : 20
            ));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Search query failed. Verify search field type and configured source filters."));
        }
    }

    @GetMapping("/{journeyCode}/instances/{instanceRef}")
    @Operation(summary = "Get journey summary, unified chronological timeline, and source metadata")
    public ResponseEntity<?> getJourneyInstance(@PathVariable String journeyCode,
                                                @PathVariable String instanceRef) {
        try {
            return ResponseEntity.ok(explorerService.getJourneyInstance(journeyCode, instanceRef));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        }
    }

    @GetMapping("/{journeyCode}/instances/{instanceRef}/sources/{sourceId}/records")
    @Operation(summary = "Get paginated source grid records")
    public ResponseEntity<?> getSourceGridRecords(
            @PathVariable String journeyCode,
            @PathVariable String instanceRef,
            @PathVariable String sourceId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            @RequestParam(required = false) String sortColumn,
            @RequestParam(required = false) String sortDirection) {
        try {
            return ResponseEntity.ok(explorerService.getSourceGridPage(
                    journeyCode, instanceRef, sourceId, page, size, sortColumn, sortDirection));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        } catch (Exception ex) {
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body(Map.of("error", "Search query failed. Verify search field type and configured source filters."));
        }
    }

    @GetMapping("/{journeyCode}/instances/{instanceRef}/sources/{sourceId}/records/{recordRef}")
    @Operation(summary = "Get record details for an event or grid row")
    public ResponseEntity<?> getRecordDetail(
            @PathVariable String journeyCode,
            @PathVariable String instanceRef,
            @PathVariable String sourceId,
            @PathVariable String recordRef,
            @RequestParam(defaultValue = "false") boolean includePayloads) {
        try {
            return ResponseEntity.ok(explorerService.getRecordDetail(
                    journeyCode, instanceRef, sourceId, recordRef, includePayloads));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        }
    }

    @GetMapping("/{journeyCode}/instances/{instanceRef}/sources/{sourceId}/records/{recordRef}/payload")
    @Operation(summary = "Lazy-load large CLOB/JSON payload columns for a selected record")
    public ResponseEntity<?> getRecordPayload(
            @PathVariable String journeyCode,
            @PathVariable String instanceRef,
            @PathVariable String sourceId,
            @PathVariable String recordRef) {
        try {
            return ResponseEntity.ok(explorerService.getRecordPayloads(
                    journeyCode, instanceRef, sourceId, recordRef));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        }
    }

    public record RootSearchRequest(String field, String operator, Object value, Integer page, Integer pageSize) {}
}
