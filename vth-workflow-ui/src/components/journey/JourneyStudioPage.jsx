import React, { useEffect, useState } from 'react';
import {
  Alert, Box, Button, Checkbox, Chip, Divider, FormControl, FormControlLabel,
  IconButton, InputLabel, List, ListItemButton, ListItemIcon, ListItemText,
  MenuItem, Paper, Select, Tab, Table, TableBody, TableCell, TableContainer,
  TableHead, TableRow, Tabs, TextField, Typography, useTheme
} from '@mui/material';
import { ReactFlow, Background, Controls } from '@xyflow/react';
import '@xyflow/react/dist/style.css';
import {
  Check, CheckCircle2, Code2, Copy, Database, Filter, GitFork, Plus, Save,
  Settings, Sparkles, Trash2
} from 'lucide-react';
import { PageHeader, EmptyState } from '../ui';

const emptyJourney = () => ({
  schemaVersion: 1,
  journeyCode: 'CAF_ONBOARDING',
  journeyName: 'CAF Onboarding',
  description: 'Investigate CAF onboarding records across staging and API audit tables.',
  rootSource: '',
  search: { defaultField: '', maxResults: 100, fields: [] },
  display: { showUnifiedTimeline: true, showSourceGrids: true, defaultView: 'TIMELINE' },
  sources: []
});

const STUDIO_STEPS = [
  { id: 0, label: 'General & Root Search', icon: Settings },
  { id: 1, label: 'Sources & Columns', icon: Database },
  { id: 2, label: 'Relationships & Graph', icon: GitFork },
  { id: 3, label: 'Filters', icon: Filter },
  { id: 4, label: 'JSON Document', icon: Code2 },
];

export const JourneyStudioPage = ({ onShowNotification }) => {
  const theme = useTheme();
  const isDark = theme.palette.mode === 'dark';

  const [journeys, setJourneys] = useState([]);
  const [config, setConfig] = useState(emptyJourney());
  const [configVersion, setConfigVersion] = useState(null);
  const [isNew, setIsNew] = useState(true);
  const [studioTab, setStudioTab] = useState(0);

  // Metadata discovery state
  const [schemas, setSchemas] = useState([]);
  const [selectedSchema, setSelectedSchema] = useState('');
  const [tables, setTables] = useState([]);
  const [selectedTableToAdd, setSelectedTableToAdd] = useState('');
  const [tableColumnsCache, setTableColumnsCache] = useState({});

  // Suggestions & validation
  const [suggestions, setSuggestions] = useState([]);
  const [validationResult, setValidationResult] = useState(null);
  const [rawJsonStr, setRawJsonStr] = useState('');
  const [copiedJson, setCopiedJson] = useState(false);

  const loadJourneyList = () => {
    fetch('/api/admin/journeys')
      .then(r => r.json())
      .then(data => setJourneys(Array.isArray(data) ? data : []))
      .catch(() => {});
  };

  useEffect(() => {
    loadJourneyList();
    fetch('/api/admin/metadata/schemas')
      .then(r => r.json())
      .then(data => {
        const list = Array.isArray(data) ? data : [];
        setSchemas(list);
        if (list.length > 0) setSelectedSchema(list[0]);
      })
      .catch(() => {});
  }, []);

  useEffect(() => {
    if (!selectedSchema) return;
    fetch(`/api/admin/metadata/tables?schema=${encodeURIComponent(selectedSchema)}`)
      .then(r => r.json())
      .then(data => setTables(Array.isArray(data) ? data : []))
      .catch(() => setTables([]));
  }, [selectedSchema]);

  useEffect(() => {
    setRawJsonStr(JSON.stringify(config, null, 2));
  }, [config]);

  const fetchColumnsForTable = async (schema, tableName) => {
    if (!tableName) return [];
    const sch = schema || '_default';
    const key = `${sch}.${tableName}`;
    if (tableColumnsCache[key]) return tableColumnsCache[key];
    try {
      const res = await fetch(`/api/admin/metadata/tables/${encodeURIComponent(sch)}/${encodeURIComponent(tableName)}/columns`);
      const cols = await res.json();
      setTableColumnsCache(prev => ({ ...prev, [key]: Array.isArray(cols) ? cols : [] }));
      return Array.isArray(cols) ? cols : [];
    } catch {
      return [];
    }
  };

  const loadExistingJourney = async (code) => {
    try {
      const res = await fetch(`/api/admin/journeys/${encodeURIComponent(code)}`);
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Failed to load journey');
      setConfig(data.config);
      setConfigVersion(data.configVersion);
      setIsNew(false);
      setValidationResult(null);
      for (const s of data.config.sources || []) {
        await fetchColumnsForTable(s.table?.schema || '_default', s.table?.name);
      }
    } catch (err) {
      onShowNotification?.(err.message, 'error');
    }
  };

  const handleAddSourceFromMetadata = async () => {
    if (!selectedTableToAdd) return;
    const tbl = tables.find(t => t.name === selectedTableToAdd);
    if (!tbl) return;

    const sch = tbl.schema || selectedSchema || '_default';
    const [cols, constraints] = await Promise.all([
      fetchColumnsForTable(sch, tbl.name),
      fetch(`/api/admin/metadata/tables/${encodeURIComponent(sch)}/${encodeURIComponent(tbl.name)}/constraints`).then(r => r.json()).catch(() => ({}))
    ]);

    const sourceId = tbl.name.toLowerCase().replace(/[^a-z0-9]+/g, '_');
    const uniqueId = config.sources.some(s => s.id === sourceId) ? `${sourceId}_${config.sources.length + 1}` : sourceId;

    const pkCols = constraints.primaryKeyColumns || [];
    const tsCol = cols.find(c => /CREATED|CHANGED|TIMESTAMP|DATE/i.test(c.name))?.name || '';
    const statusCol = cols.find(c => /STATUS/i.test(c.name))?.name || '';

    const newSource = {
      id: uniqueId,
      label: tbl.name,
      table: { connection: 'DEFAULT', schema: tbl.schema || selectedSchema || '', name: tbl.name },
      recordKey: pkCols.length > 0 ? pkCols : (cols[0] ? [cols[0].name] : []),
      relationship: config.sources.length === 0 ? null : { parentSource: config.rootSource || '', cardinality: 'ONE_TO_MANY', join: [] },
      filter: null,
      timeline: { enabled: Boolean(tsCol), title: tbl.name, timestampColumn: tsCol, statusColumn: statusCol, descriptionTemplate: '', sortPriority: (config.sources.length + 1) * 10 },
      grid: { enabled: true, title: tbl.name, pageSize: 50, defaultSort: tsCol ? { column: tsCol, direction: 'DESC' } : null, allowExport: false },
      columns: cols.map((c, idx) => {
        const isLob = /CLOB|BLOB|TEXT/i.test(c.dataType || '');
        const isPayload = /PAYLOAD|REQUEST|RESPONSE/i.test(c.name);
        return {
          name: c.name,
          label: c.name,
          dataType: c.dataType,
          renderType: isLob || isPayload ? 'JSON' : 'TEXT',
          showInGrid: !(isLob || isPayload),
          showInTimeline: idx < 3 && !(isLob || isPayload),
          showInDetail: true,
          displayOrder: idx + 1,
          sensitive: isPayload,
          loadOnExpand: isLob || isPayload,
          masking: isPayload ? 'REDACT_CONFIGURED_FIELDS' : null
        };
      })
    };

    setConfig(prev => ({
      ...prev,
      rootSource: prev.rootSource || uniqueId,
      sources: [...prev.sources, newSource]
    }));
  };

  const handleSuggestRelationships = async () => {
    try {
      const res = await fetch('/api/admin/metadata/relationships/suggest', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(config)
      });
      const data = await res.json();
      setSuggestions(Array.isArray(data) ? data : []);
    } catch (err) {
      onShowNotification?.(err.message, 'error');
    }
  };

  const acceptSuggestion = (sug) => {
    setConfig(prev => ({
      ...prev,
      sources: prev.sources.map(s => s.id === sug.childSource ? {
        ...s,
        relationship: { parentSource: sug.parentSource, cardinality: sug.cardinality, join: sug.join }
      } : s)
    }));
    setSuggestions(prev => prev.filter(x => x !== sug));
  };

  const handleValidate = async () => {
    try {
      const res = await fetch(`/api/admin/journeys/${encodeURIComponent(config.journeyCode || 'draft')}/validate`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(config)
      });
      const data = await res.json();
      setValidationResult(data);
    } catch (err) {
      onShowNotification?.(err.message, 'error');
    }
  };

  const handleSave = async () => {
    try {
      const url = isNew
        ? '/api/admin/journeys'
        : `/api/admin/journeys/${encodeURIComponent(config.journeyCode)}?expectedVersion=${configVersion}`;
      const res = await fetch(url, {
        method: isNew ? 'POST' : 'PUT',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify(config)
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Save failed');
      setConfig(data.config);
      setConfigVersion(data.configVersion);
      setIsNew(false);
      loadJourneyList();
      onShowNotification?.(`Saved ${data.journeyCode} (version ${data.configVersion})`, 'success');
    } catch (err) {
      onShowNotification?.(err.message, 'error');
    }
  };

  const updateSource = (sourceId, updater) => {
    setConfig(prev => ({
      ...prev,
      sources: prev.sources.map(s => s.id === sourceId ? updater(s) : s)
    }));
  };

  const handleCopyJson = async () => {
    try {
      await navigator.clipboard.writeText(rawJsonStr);
      setCopiedJson(true);
      setTimeout(() => setCopiedJson(false), 1800);
    } catch {
      // Clipboard unavailable
    }
  };

  // React Flow preview nodes/edges
  const flowNodes = config.sources.map((s, idx) => ({
    id: s.id,
    position: { x: (idx % 3) * 260 + 40, y: Math.floor(idx / 3) * 130 + 30 },
    data: { label: `${s.label} (${s.id === config.rootSource ? 'ROOT' : s.table?.name})` },
    style: {
      border: s.id === config.rootSource ? '2px solid #ED1B24' : `1px solid ${theme.palette.divider}`,
      borderRadius: 6,
      padding: '8px 12px',
      fontSize: 12,
      fontWeight: 600,
      background: theme.palette.background.paper,
      color: theme.palette.text.primary,
    }
  }));
  const flowEdges = config.sources
    .filter(s => s.id !== config.rootSource && s.relationship?.parentSource)
    .map(s => ({
      id: `${s.relationship.parentSource}->${s.id}`,
      source: s.relationship.parentSource,
      target: s.id,
      label: (s.relationship.join || []).map(j => `${j.parentColumn}=${j.sourceColumn}`).join(', ')
    }));

  return (
    <Box sx={{ width: '100%', px: { xs: 2.5, md: 3.5 }, py: 3 }}>
      <PageHeader
        title="Journey Configuration Studio"
        subtitle="Discover database tables, approve parent-child joins, configure filters, and publish journey schemas."
        badge={!isNew && configVersion ? `v${configVersion}` : 'New Draft'}
        actions={
          <>
            <FormControl size="small" sx={{ minWidth: 210 }}>
              <InputLabel>Load Existing</InputLabel>
              <Select label="Load Existing" value={isNew ? '' : config.journeyCode} onChange={(e) => loadExistingJourney(e.target.value)}>
                {journeys.map(j => (
                  <MenuItem key={j.journeyCode} value={j.journeyCode}>{j.journeyName} (v{j.configVersion})</MenuItem>
                ))}
              </Select>
            </FormControl>
            <Button
              variant="outlined"
              onClick={() => {
                setConfig(emptyJourney());
                setConfigVersion(null);
                setIsNew(true);
                setValidationResult(null);
              }}
            >
              New Journey
            </Button>
            <Button variant="outlined" startIcon={<CheckCircle2 size={15} />} onClick={handleValidate}>
              Validate
            </Button>
            <Button variant="contained" startIcon={<Save size={15} />} onClick={handleSave}>
              {isNew ? 'Create Journey' : `Save (v${configVersion})`}
            </Button>
          </>
        }
      />

      {validationResult && (
        <Alert severity={validationResult.valid ? 'success' : 'error'} sx={{ mb: 2.5 }}>
          {validationResult.valid ? 'Configuration is valid against live database metadata.' : (
            <ul style={{ margin: 0, paddingLeft: 18 }}>
              {(validationResult.errors || []).map((err, i) => <li key={i}>{err}</li>)}
            </ul>
          )}
        </Alert>
      )}

      {/* Mobile / Tablet Tabs */}
      <Paper variant="outlined" sx={{ display: { xs: 'block', md: 'none' }, mb: 2, overflow: 'hidden' }}>
        <Tabs value={studioTab} onChange={(_, v) => setStudioTab(v)} variant="scrollable" scrollButtons="auto">
          {STUDIO_STEPS.map((s) => (
            <Tab
              key={s.id}
              label={s.id === 1 ? `${s.label} (${config.sources.length})` : s.label}
            />
          ))}
        </Tabs>
      </Paper>

      {/* Studio Split Workspace */}
      <Box sx={{ display: 'flex', gap: 2.5, alignItems: 'flex-start' }}>
        {/* Left Vertical Step Rail (Desktop) */}
        <Paper
          variant="outlined"
          sx={{
            display: { xs: 'none', md: 'block' },
            width: 248,
            flexShrink: 0,
            overflow: 'hidden',
            position: 'sticky',
            top: 80,
          }}
        >
          <Box sx={{ px: 2, py: 1.5, borderBottom: '1px solid', borderColor: 'divider', bgcolor: 'action.hover' }}>
            <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700, textTransform: 'uppercase', letterSpacing: '0.05em' }}>
              Configuration Steps
            </Typography>
          </Box>
          <List disablePadding sx={{ p: 1 }}>
            {STUDIO_STEPS.map((step) => {
              const Icon = step.icon;
              const active = studioTab === step.id;
              return (
                <ListItemButton
                  key={step.id}
                  selected={active}
                  onClick={() => setStudioTab(step.id)}
                  sx={{
                    borderRadius: 1,
                    mb: 0.5,
                    py: 1,
                    px: 1.5,
                    '&.Mui-selected': {
                      bgcolor: 'rgba(237, 27, 36, 0.08)',
                      color: 'primary.main',
                      '&:hover': { bgcolor: 'rgba(237, 27, 36, 0.12)' },
                    },
                  }}
                >
                  <ListItemIcon sx={{ minWidth: 30, color: active ? 'primary.main' : 'text.secondary' }}>
                    <Icon size={16} />
                  </ListItemIcon>
                  <ListItemText
                    primary={step.label}
                    slotProps={{
                      primary: {
                        sx: { fontSize: '0.8125rem', fontWeight: active ? 700 : 500 }
                      }
                    }}
                  />
                  {step.id === 1 && (
                    <Chip label={config.sources.length} size="small" sx={{ height: 20, fontSize: '0.7rem', fontWeight: 700 }} />
                  )}
                </ListItemButton>
              );
            })}
          </List>
        </Paper>

        {/* Right Configuration Canvas */}
        <Paper variant="outlined" sx={{ flexGrow: 1, minWidth: 0, overflow: 'hidden' }}>
          {/* Tab 0: General & Root Search */}
          {studioTab === 0 && (
            <Box sx={{ p: 3, display: 'flex', flexDirection: 'column', gap: 2.5 }}>
              <Box>
                <Typography variant="h6" sx={{ fontWeight: 700, mb: 0.5 }}>General Settings</Typography>
                <Typography variant="body2" color="text.secondary">
                  Define the journey identifier, human-readable name, and primary root table.
                </Typography>
              </Box>

              <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: 'repeat(3, 1fr)' }, gap: 2 }}>
                <TextField
                  size="small"
                  label="Journey Code"
                  value={config.journeyCode}
                  disabled={!isNew}
                  onChange={e => setConfig({ ...config, journeyCode: e.target.value })}
                  slotProps={{ input: { sx: { fontFamily: 'monospace' } } }}
                />
                <TextField
                  size="small"
                  label="Journey Name"
                  value={config.journeyName}
                  onChange={e => setConfig({ ...config, journeyName: e.target.value })}
                />
                <FormControl size="small">
                  <InputLabel>Root Source</InputLabel>
                  <Select
                    label="Root Source"
                    value={config.rootSource || ''}
                    onChange={e => {
                      const newRoot = e.target.value;
                      setConfig(prev => ({
                        ...prev,
                        rootSource: newRoot,
                        sources: prev.sources.map(s => s.id === newRoot ? { ...s, relationship: null } : s)
                      }));
                    }}
                  >
                    {config.sources.map(s => <MenuItem key={s.id} value={s.id}>{s.label} ({s.id})</MenuItem>)}
                  </Select>
                </FormControl>
              </Box>

              <TextField
                size="small"
                fullWidth
                label="Description"
                value={config.description || ''}
                onChange={e => setConfig({ ...config, description: e.target.value })}
              />

              <Divider />

              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 1 }}>
                <Box>
                  <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>Root Search Fields</Typography>
                  <Typography variant="caption" color="text.secondary">
                    Columns exposed in Journey Explorer for operators to look up instances.
                  </Typography>
                </Box>
                <Button
                  size="small"
                  variant="outlined"
                  startIcon={<Plus size={15} />}
                  onClick={() => setConfig(prev => ({
                    ...prev,
                    search: {
                      ...prev.search,
                      fields: [...(prev.search?.fields || []), { column: '', label: '', dataType: 'VARCHAR2', operators: ['EQUALS'], default: false }]
                    }
                  }))}
                >
                  Add Search Field
                </Button>
              </Box>

              {(config.search?.fields || []).length === 0 ? (
                <EmptyState
                  icon={Settings}
                  title="No search fields configured"
                  description="Add at least one root source column so operators can query this journey in Journey Explorer."
                />
              ) : (
                <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1.5 }}>
                  {(config.search?.fields || []).map((sf, idx) => {
                    const rootSrc = config.sources.find(s => s.id === config.rootSource);
                    const rootCols = rootSrc?.columns || [];
                    return (
                      <Paper key={idx} variant="outlined" sx={{ p: 1.5, display: 'grid', gridTemplateColumns: { xs: '1fr', md: '1.2fr 1.2fr 1.5fr auto' }, gap: 1.5, alignItems: 'center' }}>
                        <FormControl size="small" fullWidth>
                          <InputLabel>Root Column</InputLabel>
                          <Select
                            label="Root Column"
                            value={sf.column}
                            onChange={(e) => {
                              const colName = e.target.value;
                              const colMeta = rootCols.find(c => c.name === colName);
                              const updated = [...config.search.fields];
                              updated[idx] = { ...sf, column: colName, label: sf.label || colName, dataType: colMeta?.dataType || 'VARCHAR2' };
                              setConfig({ ...config, search: { ...config.search, fields: updated } });
                            }}
                          >
                            {rootCols.map(c => <MenuItem key={c.name} value={c.name}>{c.name}</MenuItem>)}
                          </Select>
                        </FormControl>
                        <TextField
                          size="small"
                          label="Display Label"
                          value={sf.label}
                          onChange={e => {
                            const updated = [...config.search.fields];
                            updated[idx] = { ...sf, label: e.target.value };
                            setConfig({ ...config, search: { ...config.search, fields: updated } });
                          }}
                        />
                        <TextField
                          size="small"
                          label="Operators (comma-sep)"
                          value={(sf.operators || []).join(',')}
                          onChange={e => {
                            const updated = [...config.search.fields];
                            updated[idx] = { ...sf, operators: e.target.value.split(',').map(x => x.trim()).filter(Boolean) };
                            setConfig({ ...config, search: { ...config.search, fields: updated } });
                          }}
                        />
                        <IconButton
                          size="small"
                          color="error"
                          onClick={() => {
                            const updated = config.search.fields.filter((_, i) => i !== idx);
                            setConfig({ ...config, search: { ...config.search, fields: updated } });
                          }}
                        >
                          <Trash2 size={16} />
                        </IconButton>
                      </Paper>
                    );
                  })}
                </Box>
              )}
            </Box>
          )}

          {/* Tab 1: Sources & Columns */}
          {studioTab === 1 && (
            <Box sx={{ p: 3, display: 'flex', flexDirection: 'column', gap: 2.5 }}>
              <Box>
                <Typography variant="h6" sx={{ fontWeight: 700, mb: 0.5 }}>Data Sources & Columns</Typography>
                <Typography variant="body2" color="text.secondary">
                  Add database tables or views and configure timeline mapping, record keys, and lazy-loaded payload columns.
                </Typography>
              </Box>

              <Paper variant="outlined" sx={{ p: 2, bgcolor: 'action.hover', display: 'flex', gap: 1.5, flexWrap: 'wrap', alignItems: 'center' }}>
                <FormControl size="small" sx={{ minWidth: 180 }}>
                  <InputLabel>Schema</InputLabel>
                  <Select label="Schema" value={selectedSchema} onChange={e => setSelectedSchema(e.target.value)}>
                    {schemas.map(s => <MenuItem key={s} value={s}>{s}</MenuItem>)}
                  </Select>
                </FormControl>
                <FormControl size="small" sx={{ minWidth: 280, flexGrow: 1, maxWidth: 420 }}>
                  <InputLabel>Table / View</InputLabel>
                  <Select label="Table / View" value={selectedTableToAdd} onChange={e => setSelectedTableToAdd(e.target.value)}>
                    {tables.map(t => <MenuItem key={t.name} value={t.name}>{t.name} ({t.type})</MenuItem>)}
                  </Select>
                </FormControl>
                <Button variant="contained" startIcon={<Plus size={15} />} onClick={handleAddSourceFromMetadata} disabled={!selectedTableToAdd}>
                  Add Source
                </Button>
              </Paper>

              {config.sources.length === 0 ? (
                <EmptyState
                  icon={Database}
                  title="No sources added yet"
                  description="Select a schema and table above to register your root source and child audit or staging tables."
                />
              ) : (
                config.sources.map((src) => (
                  <Paper key={src.id} variant="outlined" sx={{ p: 2.5 }}>
                    <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 2, flexWrap: 'wrap', gap: 1.5 }}>
                      <Box sx={{ display: 'flex', gap: 1.5, alignItems: 'center', flexWrap: 'wrap' }}>
                        <Chip
                          label={src.id === config.rootSource ? 'ROOT' : 'CHILD'}
                          color={src.id === config.rootSource ? 'error' : 'default'}
                          size="small"
                          sx={{ fontWeight: 700 }}
                        />
                        <TextField
                          size="small"
                          label="Source Label"
                          value={src.label || ''}
                          onChange={e => updateSource(src.id, s => ({ ...s, label: e.target.value }))}
                        />
                        <Typography variant="caption" color="text.secondary" sx={{ fontFamily: 'monospace' }}>
                          {src.table?.schema}.{src.table?.name}
                        </Typography>
                      </Box>
                      <IconButton
                        size="small"
                        color="error"
                        onClick={() => setConfig(prev => ({ ...prev, sources: prev.sources.filter(x => x.id !== src.id) }))}
                      >
                        <Trash2 size={16} />
                      </IconButton>
                    </Box>

                    <Box sx={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(190px, 1fr))', gap: 1.5, mb: 2 }}>
                      <TextField
                        size="small"
                        label="Record Key (comma-sep)"
                        value={(src.recordKey || []).join(',')}
                        onChange={e => updateSource(src.id, s => ({ ...s, recordKey: e.target.value.split(',').map(x => x.trim()).filter(Boolean) }))}
                      />
                      <TextField
                        size="small"
                        label="Timeline Title"
                        value={src.timeline?.title || ''}
                        onChange={e => updateSource(src.id, s => ({ ...s, timeline: { ...s.timeline, enabled: true, title: e.target.value } }))}
                      />
                      <FormControl size="small">
                        <InputLabel>Timestamp Col</InputLabel>
                        <Select
                          label="Timestamp Col"
                          value={src.timeline?.timestampColumn || ''}
                          onChange={e => updateSource(src.id, s => ({ ...s, timeline: { ...s.timeline, enabled: Boolean(e.target.value), timestampColumn: e.target.value } }))}
                        >
                          <MenuItem value="">None</MenuItem>
                          {(src.columns || []).map(c => <MenuItem key={c.name} value={c.name}>{c.name}</MenuItem>)}
                        </Select>
                      </FormControl>
                      <FormControl size="small">
                        <InputLabel>Status Col</InputLabel>
                        <Select
                          label="Status Col"
                          value={src.timeline?.statusColumn || ''}
                          onChange={e => updateSource(src.id, s => ({ ...s, timeline: { ...s.timeline, statusColumn: e.target.value } }))}
                        >
                          <MenuItem value="">None</MenuItem>
                          {(src.columns || []).map(c => <MenuItem key={c.name} value={c.name}>{c.name}</MenuItem>)}
                        </Select>
                      </FormControl>
                    </Box>

                    <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: 1, flexWrap: 'wrap', gap: 1 }}>
                      <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600 }}>
                        Column Visibility &amp; Behavior:
                      </Typography>
                      <Button
                        size="small"
                        variant="text"
                        onClick={() => updateSource(src.id, s => ({
                          ...s,
                          columns: (s.columns || []).map(c => ({
                            ...c,
                            showInTimeline: false,
                            showInGrid: false,
                            showInDetail: true,
                          }))
                        }))}
                        sx={{ fontSize: '11px', py: 0.25 }}
                      >
                        Inspect Only (Hide All from Main)
                      </Button>
                    </Box>
                    <TableContainer component={Paper} variant="outlined" sx={{ maxHeight: 320 }}>
                      <Table size="small" stickyHeader>
                        <TableHead>
                          <TableRow>
                            <TableCell>Column</TableCell>
                            <TableCell>Type</TableCell>
                            <TableCell align="center">Timeline</TableCell>
                            <TableCell align="center">Grid (Main)</TableCell>
                            <TableCell align="center">Inspect</TableCell>
                            <TableCell align="center">Lazy</TableCell>
                            <TableCell align="center">Sensitive</TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {(src.columns || []).map((col, cIdx) => {
                            const toggleColProp = (prop) => updateSource(src.id, s => {
                              const cols = [...s.columns];
                              cols[cIdx] = { ...col, [prop]: !col[prop] };
                              return { ...s, columns: cols };
                            });
                            return (
                              <TableRow key={col.name} hover>
                                <TableCell sx={{ fontFamily: 'monospace', fontSize: '12px', fontWeight: 500 }}>
                                  {col.name}
                                </TableCell>
                                <TableCell sx={{ fontFamily: 'monospace', fontSize: '11px', color: 'text.secondary' }}>
                                  {col.dataType || '—'}
                                </TableCell>
                                <TableCell align="center" sx={{ p: 0.5 }}>
                                  <Checkbox size="small" checked={Boolean(col.showInTimeline)} onChange={() => toggleColProp('showInTimeline')} />
                                </TableCell>
                                <TableCell align="center" sx={{ p: 0.5 }}>
                                  <Checkbox size="small" checked={Boolean(col.showInGrid)} onChange={() => toggleColProp('showInGrid')} />
                                </TableCell>
                                <TableCell align="center" sx={{ p: 0.5 }}>
                                  <Checkbox size="small" checked={col.showInDetail !== false} onChange={() => toggleColProp('showInDetail')} />
                                </TableCell>
                                <TableCell align="center" sx={{ p: 0.5 }}>
                                  <Checkbox size="small" checked={Boolean(col.loadOnExpand)} onChange={() => toggleColProp('loadOnExpand')} />
                                </TableCell>
                                <TableCell align="center" sx={{ p: 0.5 }}>
                                  <Checkbox size="small" color="warning" checked={Boolean(col.sensitive)} onChange={() => toggleColProp('sensitive')} />
                                </TableCell>
                              </TableRow>
                            );
                          })}
                        </TableBody>
                      </Table>
                    </TableContainer>
                  </Paper>
                ))
              )}
            </Box>
          )}

          {/* Tab 2: Relationships & Graph */}
          {studioTab === 2 && (
            <Box sx={{ p: 3, display: 'flex', flexDirection: 'column', gap: 2.5 }}>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 1 }}>
                <Box>
                  <Typography variant="h6" sx={{ fontWeight: 700, mb: 0.5 }}>Parent-Child Relationships</Typography>
                  <Typography variant="body2" color="text.secondary">
                    Map join keys from child staging and audit tables back to the root or intermediate parent source.
                  </Typography>
                </Box>
                <Button variant="outlined" startIcon={<Sparkles size={15} />} onClick={handleSuggestRelationships}>
                  Auto-Suggest Joins
                </Button>
              </Box>

              {suggestions.length > 0 && (
                <Paper variant="outlined" sx={{ p: 2, bgcolor: 'rgba(59, 130, 246, 0.05)' }}>
                  <Typography variant="subtitle2" sx={{ fontWeight: 700, mb: 1 }}>Suggested Joins (Review & Approve)</Typography>
                  {suggestions.map((sug, i) => (
                    <Box
                      key={i}
                      sx={{
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'center',
                        py: 1,
                        borderBottom: i < suggestions.length - 1 ? '1px solid' : 'none',
                        borderColor: 'divider',
                      }}
                    >
                      <Typography variant="body2">
                        <b>{sug.parentSource}</b> &rarr; <b>{sug.childSource}</b> ({sug.join.map(j => `${j.parentColumn} = ${j.sourceColumn}`).join(' AND ')})
                        <Chip label={`${sug.confidence} (${sug.evidenceType})`} size="small" sx={{ ml: 1 }} />
                      </Typography>
                      <Button size="small" variant="outlined" startIcon={<Check size={14} />} onClick={() => acceptSuggestion(sug)}>
                        Accept
                      </Button>
                    </Box>
                  ))}
                </Paper>
              )}

              {config.sources.filter(s => s.id !== config.rootSource).map(src => {
                const parent = config.sources.find(p => p.id === src.relationship?.parentSource);
                return (
                  <Paper
                    key={src.id}
                    variant="outlined"
                    sx={{
                      p: 2,
                      display: 'grid',
                      gridTemplateColumns: { xs: '1fr', lg: '200px repeat(3, 1fr)' },
                      gap: 1.5,
                      alignItems: 'center',
                    }}
                  >
                    <Typography variant="subtitle2" sx={{ fontWeight: 700 }} noWrap>
                      {src.label} ({src.id})
                    </Typography>
                    <FormControl size="small" fullWidth>
                      <InputLabel>Parent Source</InputLabel>
                      <Select
                        label="Parent Source"
                        value={src.relationship?.parentSource || ''}
                        onChange={e => updateSource(src.id, s => ({
                          ...s,
                          relationship: { ...(s.relationship || { cardinality: 'ONE_TO_MANY', join: [] }), parentSource: e.target.value }
                        }))}
                      >
                        {config.sources.filter(p => p.id !== src.id).map(p => <MenuItem key={p.id} value={p.id}>{p.label} ({p.id})</MenuItem>)}
                      </Select>
                    </FormControl>
                    <FormControl size="small" fullWidth>
                      <InputLabel>Parent Column</InputLabel>
                      <Select
                        label="Parent Column"
                        value={src.relationship?.join?.[0]?.parentColumn || ''}
                        onChange={e => updateSource(src.id, s => ({
                          ...s,
                          relationship: { ...s.relationship, join: [{ parentColumn: e.target.value, sourceColumn: s.relationship?.join?.[0]?.sourceColumn || '' }] }
                        }))}
                      >
                        {(parent?.columns || []).map(c => <MenuItem key={c.name} value={c.name}>{c.name}</MenuItem>)}
                      </Select>
                    </FormControl>
                    <FormControl size="small" fullWidth>
                      <InputLabel>Child Column</InputLabel>
                      <Select
                        label="Child Column"
                        value={src.relationship?.join?.[0]?.sourceColumn || ''}
                        onChange={e => updateSource(src.id, s => ({
                          ...s,
                          relationship: { ...s.relationship, join: [{ parentColumn: s.relationship?.join?.[0]?.parentColumn || '', sourceColumn: e.target.value }] }
                        }))}
                      >
                        {(src.columns || []).map(c => <MenuItem key={c.name} value={c.name}>{c.name}</MenuItem>)}
                      </Select>
                    </FormControl>
                  </Paper>
                );
              })}

              <Box
                sx={{
                  height: 380,
                  border: '1px solid',
                  borderColor: 'divider',
                  borderRadius: 1.5,
                  overflow: 'hidden',
                  bgcolor: isDark ? '#0B0F19' : '#F8FAFC',
                }}
              >
                <ReactFlow nodes={flowNodes} edges={flowEdges} fitView>
                  <Background />
                  <Controls />
                </ReactFlow>
              </Box>
            </Box>
          )}

          {/* Tab 3: Filters */}
          {studioTab === 3 && (
            <Box sx={{ p: 3, display: 'flex', flexDirection: 'column', gap: 2 }}>
              <Box>
                <Typography variant="h6" sx={{ fontWeight: 700, mb: 0.5 }}>Source Filters</Typography>
                <Typography variant="body2" color="text.secondary">
                  Optionally restrict rows queried from each source using a safe UI condition or admin SQL predicate.
                </Typography>
              </Box>

              {config.sources.map(src => (
                <Paper key={src.id} variant="outlined" sx={{ p: 2 }}>
                  <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', mb: src.filter ? 1.5 : 0 }}>
                    <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>{src.label} ({src.id})</Typography>
                    <FormControlLabel
                      control={
                        <Checkbox
                          size="small"
                          checked={Boolean(src.filter)}
                          onChange={e => updateSource(src.id, s => ({
                            ...s,
                            filter: e.target.checked ? { mode: 'BUILDER', where: { and: [{ field: s.columns?.[0]?.name || '', operator: 'EQUALS', value: { kind: 'CONSTANT', dataType: 'VARCHAR2', value: '' } }] } } : null
                          }))}
                        />
                      }
                      label="Enable Filter"
                    />
                  </Box>
                  {src.filter && (
                    <Box sx={{ display: 'grid', gridTemplateColumns: { xs: '1fr', md: src.filter.mode === 'SQL_PREDICATE' ? '180px 1fr' : '180px 1fr 160px 1fr' }, gap: 1.5, alignItems: 'center' }}>
                      <FormControl size="small" fullWidth>
                        <InputLabel>Mode</InputLabel>
                        <Select
                          label="Mode"
                          value={src.filter.mode || 'BUILDER'}
                          onChange={e => updateSource(src.id, s => ({
                            ...s,
                            filter: { ...s.filter, mode: e.target.value }
                          }))}
                        >
                          <MenuItem value="BUILDER">BUILDER (Safe UI)</MenuItem>
                          <MenuItem value="SQL_PREDICATE">SQL_PREDICATE (Admin)</MenuItem>
                        </Select>
                      </FormControl>

                      {src.filter.mode === 'SQL_PREDICATE' ? (
                        <TextField
                          size="small"
                          fullWidth
                          label="SQL Boolean Predicate (named binds only, e.g. NVL(IS_DELETED, 'N') = 'N')"
                          value={src.filter.predicate || ''}
                          onChange={e => updateSource(src.id, s => ({ ...s, filter: { ...s.filter, predicate: e.target.value } }))}
                        />
                      ) : (
                        <>
                          <FormControl size="small" fullWidth>
                            <InputLabel>Column</InputLabel>
                            <Select
                              label="Column"
                              value={src.filter.where?.and?.[0]?.field || ''}
                              onChange={e => updateSource(src.id, s => {
                                const cond = s.filter.where?.and?.[0] || {};
                                return { ...s, filter: { ...s.filter, where: { and: [{ ...cond, field: e.target.value }] } } };
                              })}
                            >
                              {(src.columns || []).map(c => <MenuItem key={c.name} value={c.name}>{c.name}</MenuItem>)}
                            </Select>
                          </FormControl>
                          <FormControl size="small" fullWidth>
                            <InputLabel>Operator</InputLabel>
                            <Select
                              label="Operator"
                              value={src.filter.where?.and?.[0]?.operator || 'EQUALS'}
                              onChange={e => updateSource(src.id, s => {
                                const cond = s.filter.where?.and?.[0] || {};
                                return { ...s, filter: { ...s.filter, where: { and: [{ ...cond, operator: e.target.value }] } } };
                              })}
                            >
                              {['EQUALS', 'NOT_EQUALS', 'STARTS_WITH', 'CONTAINS', 'IS_NULL', 'IS_NOT_NULL'].map(op => <MenuItem key={op} value={op}>{op}</MenuItem>)}
                            </Select>
                          </FormControl>
                          <TextField
                            size="small"
                            fullWidth
                            label="Constant Value"
                            value={src.filter.where?.and?.[0]?.value?.value ?? ''}
                            onChange={e => updateSource(src.id, s => {
                              const cond = s.filter.where?.and?.[0] || {};
                              return { ...s, filter: { ...s.filter, where: { and: [{ ...cond, value: { kind: 'CONSTANT', dataType: 'VARCHAR2', value: e.target.value } }] } } };
                            })}
                          />
                        </>
                      )}
                    </Box>
                  )}
                </Paper>
              ))}
            </Box>
          )}

          {/* Tab 4: JSON Document */}
          {studioTab === 4 && (
            <Box sx={{ p: 3, display: 'flex', flexDirection: 'column', gap: 2 }}>
              <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 1 }}>
                <Box>
                  <Typography variant="h6" sx={{ fontWeight: 700, mb: 0.25 }}>Journey JSON Document</Typography>
                  <Typography variant="caption" color="text.secondary">
                    Direct schema view. Edit JSON and click Apply JSON Edits to sync with the studio state.
                  </Typography>
                </Box>
                <Box sx={{ display: 'flex', gap: 1 }}>
                  <Button
                    size="small"
                    variant="outlined"
                    startIcon={copiedJson ? <Check size={14} /> : <Copy size={14} />}
                    onClick={handleCopyJson}
                  >
                    {copiedJson ? 'Copied' : 'Copy JSON'}
                  </Button>
                  <Button
                    size="small"
                    variant="contained"
                    onClick={() => {
                      try {
                        setConfig(JSON.parse(rawJsonStr));
                        onShowNotification?.('Applied JSON to studio state', 'success');
                      } catch (err) {
                        onShowNotification?.('Invalid JSON: ' + err.message, 'error');
                      }
                    }}
                  >
                    Apply JSON Edits
                  </Button>
                </Box>
              </Box>

              <TextField
                fullWidth
                multiline
                rows={22}
                value={rawJsonStr}
                onChange={(e) => setRawJsonStr(e.target.value)}
                slotProps={{
                  input: {
                    sx: {
                      fontFamily: '"JetBrains Mono", "Fira Code", monospace',
                      fontSize: '0.78rem',
                      lineHeight: 1.55,
                      bgcolor: isDark ? '#0B0F19' : '#0F172A',
                      color: '#E2E8F0',
                    }
                  }
                }}
              />
            </Box>
          )}
        </Paper>
      </Box>
    </Box>
  );
};
