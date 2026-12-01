package com.vi.atlas.workflow.journeyviewer.runtime;

import com.vi.atlas.workflow.journeyviewer.config.model.JourneyConfiguration;
import com.vi.atlas.workflow.journeyviewer.config.model.SourceConfig;
import com.vi.atlas.workflow.journeyviewer.security.DataMaskingService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Normalizes rows from timeline-enabled sources into a deterministic chronological timeline.
 * Rows without timestamps are preserved with {@code undated = true} rather than substituting now().
 */
@Service
public class TimelineAssembler {

    private static final Pattern TEMPLATE_PLACEHOLDER = Pattern.compile("\\{([A-Za-z0-9_]+)\\}");

    private final DataMaskingService maskingService;

    @Autowired
    public TimelineAssembler(DataMaskingService maskingService) {
        this.maskingService = maskingService;
    }

    public List<Map<String, Object>> assemble(JourneyConfiguration config,
                                              Map<String, List<Map<String, Object>>> rowsBySource,
                                              ReferenceCodec referenceCodec) {
        List<SortableEvent> sortable = new ArrayList<>();

        for (SourceConfig src : config.getSources()) {
            if (src.getTimeline() == null || !src.getTimeline().isEnabled()) {
                continue;
            }
            List<Map<String, Object>> rows = rowsBySource.getOrDefault(src.getId(), List.of());
            SourceConfig.TimelineConfig tl = src.getTimeline();
            int sortPriority = tl.getSortPriority() != null ? tl.getSortPriority() : 100;

            for (Map<String, Object> row : rows) {
                Map<String, Object> recordKeyMap = RelationshipResolver.extractRecordKeyMap(src.getRecordKey(), row);
                String recordKeyStr = RelationshipResolver.buildCompositeKeyString(src.getRecordKey(), row);
                String recordRef = referenceCodec.encode(recordKeyMap);

                Instant ts = parseInstant(RelationshipResolver.getCaseInsensitive(row, tl.getTimestampColumn()));
                Object rawStatusObj = tl.getStatusColumn() != null
                        ? RelationshipResolver.getCaseInsensitive(row, tl.getStatusColumn())
                        : null;
                String rawStatus = rawStatusObj != null ? String.valueOf(rawStatusObj) : null;

                Map<String, Object> summaryFields = new LinkedHashMap<>();
                if (src.getColumns() != null) {
                    for (SourceConfig.ColumnConfig cc : src.getColumns()) {
                        if (cc.isShowInTimeline() && !cc.isLoadOnExpand()) {
                            Object val = RelationshipResolver.getCaseInsensitive(row, cc.getName());
                            summaryFields.put(cc.getName(), maskingService.maskFieldValue(cc, val));
                        }
                    }
                }

                boolean hasPayloadCols = src.getColumns() != null && src.getColumns().stream()
                        .anyMatch(c -> c.isLoadOnExpand() || "JSON".equalsIgnoreCase(c.getRenderType()));

                Map<String, Object> event = new LinkedHashMap<>();
                event.put("eventId", src.getId() + ":" + recordKeyStr);
                event.put("sourceId", src.getId());
                event.put("sourceLabel", src.getLabel() != null ? src.getLabel() : src.getId());
                event.put("recordRef", recordRef);
                event.put("recordKey", recordKeyMap);
                event.put("title", tl.getTitle() != null && !tl.getTitle().isBlank() ? tl.getTitle() : src.getLabel());
                event.put("description", renderDescription(tl.getDescriptionTemplate(), row));
                event.put("timestamp", ts != null ? ts.toString() : null);
                event.put("undated", ts == null);
                event.put("rawStatus", rawStatus);
                event.put("semanticStatus", toSemanticStatus(rawStatus));
                event.put("summaryFields", summaryFields);
                event.put("hasExpandableDetails", true);
                event.put("hasPayloads", hasPayloadCols);

                sortable.add(new SortableEvent(ts, sortPriority, recordKeyStr, event));
            }
        }

        sortable.sort(Comparator
                .comparing((SortableEvent e) -> e.timestamp == null ? 1 : 0)
                .thenComparing(e -> e.timestamp, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparingInt(e -> e.sortPriority)
                .thenComparing(e -> e.recordKey));

        List<Map<String, Object>> result = new ArrayList<>(sortable.size());
        for (SortableEvent se : sortable) {
            result.add(se.event);
        }
        return result;
    }

    private String renderDescription(String template, Map<String, Object> row) {
        if (template == null || template.isBlank()) {
            return null;
        }
        Matcher m = TEMPLATE_PLACEHOLDER.matcher(template);
        StringBuilder sb = new StringBuilder();
        while (m.find()) {
            String colName = m.group(1);
            Object val = RelationshipResolver.getCaseInsensitive(row, colName);
            m.appendReplacement(sb, Matcher.quoteReplacement(val != null ? String.valueOf(val) : ""));
        }
        m.appendTail(sb);
        return sb.toString();
    }

    private String toSemanticStatus(String raw) {
        if (raw == null || raw.isBlank()) return "INFO";
        String u = raw.toUpperCase(Locale.ROOT);
        if (u.contains("FAIL") || u.contains("ERR") || u.contains("REJ") || u.contains("DEL") || u.contains("EXHAUST")) {
            return "FAILED";
        }
        if (u.contains("SUCC") || u.contains("COMP") || u.contains("APP") || u.contains("ACCEPT") || u.contains("OK") || u.contains("CONSUMED")) {
            return "SUCCESS";
        }
        if (u.contains("PEND") || u.contains("WAIT") || u.contains("STAG") || u.contains("PROG") || u.contains("REVIEW")) {
            return "PENDING";
        }
        return "INFO";
    }

    private Instant parseInstant(Object val) {
        if (val == null) return null;
        if (val instanceof Instant inst) return inst;
        if (val instanceof LocalDateTime ldt) return ldt.toInstant(ZoneOffset.UTC);
        try {
            return Instant.parse(String.valueOf(val));
        } catch (Exception ignored) {
            return null;
        }
    }

    private record SortableEvent(Instant timestamp, int sortPriority, String recordKey, Map<String, Object> event) {}
}
