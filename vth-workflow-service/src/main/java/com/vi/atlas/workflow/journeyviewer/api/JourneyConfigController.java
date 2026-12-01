package com.vi.atlas.workflow.journeyviewer.api;

import com.vi.atlas.workflow.journeyviewer.config.model.JourneyConfiguration;
import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import com.vi.atlas.workflow.journeyviewer.config.service.JourneyConfigService;
import com.vi.atlas.workflow.journeyviewer.metadata.DatabaseMetadataService;
import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import com.vi.atlas.workflow.journeyviewer.query.FilterCompiler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/journeys")
@CrossOrigin(origins = "*")
@Tag(name = "Journey Viewer Configuration API", description = "Manage and validate JSON journey configurations")
public class JourneyConfigController {

    private final JourneyConfigService configService;
    private final DatabaseMetadataService metadataService;
    private final FilterCompiler filterCompiler;

    @Autowired
    public JourneyConfigController(JourneyConfigService configService,
                                 DatabaseMetadataService metadataService,
                                 FilterCompiler filterCompiler) {
        this.configService = configService;
        this.metadataService = metadataService;
        this.filterCompiler = filterCompiler;
    }

    @GetMapping
    @Operation(summary = "List all journey configurations")
    public List<Map<String, Object>> listJourneys() {
        return configService.listAll();
    }

    @GetMapping("/{journeyCode}")
    @Operation(summary = "Retrieve journey JSON configuration and version")
    public ResponseEntity<?> getJourney(@PathVariable String journeyCode) {
        try {
            return ResponseEntity.ok(configService.getConfigResponse(journeyCode));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping
    @Operation(summary = "Create a new journey configuration")
    public ResponseEntity<?> createJourney(@RequestBody JourneyConfiguration config,
                                           @RequestHeader(value = "X-User-Id", required = false) String userId) {
        try {
            return ResponseEntity.status(HttpStatus.CREATED).body(configService.create(config, userId));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PutMapping("/{journeyCode}")
    @Operation(summary = "Update journey configuration with optimistic locking")
    public ResponseEntity<?> updateJourney(@PathVariable String journeyCode,
                                           @RequestParam(required = false) Long expectedVersion,
                                           @RequestHeader(value = "X-User-Id", required = false) String userId,
                                           @RequestBody JourneyConfiguration config) {
        try {
            return ResponseEntity.ok(configService.update(journeyCode, expectedVersion, config, userId));
        } catch (OptimisticLockingFailureException ex) {
            return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", ex.getMessage()));
        } catch (IllegalArgumentException ex) {
            return ResponseEntity.badRequest().body(Map.of("error", ex.getMessage()));
        }
    }

    @PostMapping("/{journeyCode}/validate")
    @Operation(summary = "Validate a journey configuration against database metadata")
    public Map<String, Object> validateJourney(@PathVariable String journeyCode,
                                               @RequestBody JourneyConfiguration config) {
        if (config.getJourneyCode() == null || config.getJourneyCode().isBlank()) {
            config.setJourneyCode(journeyCode);
        }
        List<String> errors = configService.validate(config);
        return Map.of("valid", errors.isEmpty(), "errors", errors);
    }

    @PostMapping("/{journeyCode}/filters/validate")
    @Operation(summary = "Validate a draft source filter without executing an unrestricted query")
    public ResponseEntity<?> validateFilter(@PathVariable String journeyCode,
                                            @RequestBody FilterValidationRequest request) {
        try {
            if (request.source() == null || request.source().getTable() == null) {
                return ResponseEntity.badRequest().body(Map.of("valid", false, "error", "Source table configuration is required."));
            }
            TableMetadata meta = metadataService.getTableMetadata(
                    request.source().getTable().getConnection(),
                    request.source().getTable().getSchema(),
                    request.source().getTable().getName()
            );
            FilterCompiler.CompiledFilter compiled = filterCompiler.compile(
                    request.filter(), meta, Map.of(), Map.of(), null);
            return ResponseEntity.ok(Map.of(
                    "valid", true,
                    "compiledPredicate", compiled.predicateSql(),
                    "parameterCount", compiled.bindValues().size()
            ));
        } catch (Exception ex) {
            return ResponseEntity.badRequest().body(Map.of("valid", false, "error", ex.getMessage()));
        }
    }

    public record FilterValidationRequest(SourceConfig source, SourceConfig.FilterConfig filter) {}
}
