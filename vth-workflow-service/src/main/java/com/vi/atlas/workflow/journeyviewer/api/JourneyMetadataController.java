package com.vi.atlas.workflow.journeyviewer.api;

import com.vi.atlas.workflow.journeyviewer.config.model.JourneyConfiguration;
import com.vi.atlas.workflow.journeyviewer.metadata.DatabaseMetadataService;
import com.vi.atlas.workflow.journeyviewer.metadata.RelationshipSuggestionService;
import com.vi.atlas.workflow.journeyviewer.metadata.model.RelationshipSuggestion;
import com.vi.atlas.workflow.journeyviewer.metadata.model.TableMetadata;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/metadata")
@CrossOrigin(origins = "*")
@Tag(name = "Journey Viewer Metadata API", description = "Discover schemas, tables, columns, constraints, and candidate join relationships")
public class JourneyMetadataController {

    private final DatabaseMetadataService metadataService;
    private final RelationshipSuggestionService suggestionService;

    @Autowired
    public JourneyMetadataController(DatabaseMetadataService metadataService,
                                     RelationshipSuggestionService suggestionService) {
        this.metadataService = metadataService;
        this.suggestionService = suggestionService;
    }

    @GetMapping("/connections")
    @Operation(summary = "List configured logical database connections")
    public List<Map<String, String>> listConnections() {
        return metadataService.listConnections();
    }

    @GetMapping("/schemas")
    @Operation(summary = "List permitted database schemas")
    public List<String> listSchemas(@RequestParam(defaultValue = "DEFAULT") String connection) {
        return metadataService.listSchemas(connection);
    }

    @GetMapping("/tables")
    @Operation(summary = "List tables and views in a schema")
    public List<Map<String, String>> listTables(
            @RequestParam(defaultValue = "DEFAULT") String connection,
            @RequestParam(required = false) String schema) {
        return metadataService.listTables(connection, schema);
    }

    @GetMapping("/tables/{schema}/{table}/columns")
    @Operation(summary = "Discover columns and types for a table or view")
    public List<TableMetadata.ColumnMetadata> getColumns(
            @PathVariable String schema,
            @PathVariable String table,
            @RequestParam(defaultValue = "DEFAULT") String connection) {
        String resolvedSchema = "_default".equals(schema) ? null : schema;
        return metadataService.getTableMetadata(connection, resolvedSchema, table).getColumns();
    }

    @GetMapping("/tables/{schema}/{table}/constraints")
    @Operation(summary = "Discover primary keys, unique indexes, and foreign keys")
    public Map<String, Object> getConstraints(
            @PathVariable String schema,
            @PathVariable String table,
            @RequestParam(defaultValue = "DEFAULT") String connection) {
        String resolvedSchema = "_default".equals(schema) ? null : schema;
        TableMetadata meta = metadataService.getTableMetadata(connection, resolvedSchema, table);
        return Map.of(
                "primaryKeyColumns", meta.getPrimaryKeyColumns(),
                "uniqueKeySets", meta.getUniqueKeySets(),
                "foreignKeys", meta.getForeignKeys()
        );
    }

    @PostMapping("/relationships/suggest")
    @Operation(summary = "Suggest candidate parent-child join relationships between sources")
    public List<RelationshipSuggestion> suggestRelationships(@RequestBody JourneyConfiguration config) {
        return suggestionService.suggestRelationships(config.getSources(), config.getRootSource());
    }
}
