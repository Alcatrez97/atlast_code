import React, { useEffect, useState } from 'react';
import {
  Alert, Box, Button, Chip, CircularProgress, Collapse, Dialog, DialogContent,
  DialogTitle, Divider, FormControl, IconButton, InputLabel, MenuItem, Paper,
  Select, Tab, Table, TableBody, TableCell, TableContainer, TableHead,
  TablePagination, TableRow, Tabs, TextField, Tooltip, Typography
} from '@mui/material';
import {
  AlertTriangle, Check, CheckCircle2, ChevronDown, ChevronRight, Clock, Copy,
  Database, Eye, FileJson, Layers, RefreshCw, Search, Terminal, X, XCircle
} from 'lucide-react';
import { EmptyState, PageHeader, StatusBadge } from '../ui';

const formatTimestamp = (ts) => {
  if (!ts) return 'No timestamp';
  try {
    const d = new Date(ts);
    if (Number.isNaN(d.getTime())) return String(ts);
    return `${d.toLocaleString('en-IN', {
      timeZone: 'Asia/Kolkata',
      year: 'numeric',
      month: 'short',
      day: '2-digit',
      hour: '2-digit',
      minute: '2-digit',
      second: '2-digit',
      hour12: false,
    })} IST`;
  } catch {
    return String(ts);
  }
};

const formatJsonString = (raw) => {
  if (raw === null || raw === undefined) return 'null';
  if (typeof raw !== 'string') return JSON.stringify(raw, null, 2);
  try {
    return JSON.stringify(JSON.parse(raw), null, 2);
  } catch {
    return raw;
  }
};

const highlightJsonLine = (line) => {
  const tokenRegex = /("(\\u[a-zA-Z0-9]{4}|\\[^u]|[^\\"])*"(\s*:)?|\b(true|false|null)\b|-?\d+(?:\.\d*)?(?:[eE][+-]?\d+)?)/g;
  const parts = [];
  let lastIndex = 0;
  let match;

  while ((match = tokenRegex.exec(line)) !== null) {
    if (match.index > lastIndex) {
      parts.push(line.slice(lastIndex, match.index));
    }
    const token = match[0];
    let color = '#94A3B8';
    if (/^"/.test(token)) {
      color = /:$/.test(token) ? '#7DD3FC' : '#86EFAC';
    } else if (/true|false/.test(token)) {
      color = '#FDBA74';
    } else if (/null/.test(token)) {
      color = '#F87171';
    } else {
      color = '#C4B5FD';
    }
    parts.push(
      <Box key={`${match.index}-${token}`} component="span" sx={{ color }}>
        {token}
      </Box>
    );
    lastIndex = match.index + token.length;
  }

  if (lastIndex < line.length) {
    parts.push(line.slice(lastIndex));
  }
  return parts.length > 0 ? parts : line;
};

const JsonPayloadBlock = ({ col, payload }) => {
  const [expanded, setExpanded] = useState(false);
  const [copied, setCopied] = useState(false);
  const formatted = formatJsonString(payload.content);
  const lines = formatted.split('\n');
  const isRequest = /req/i.test(col) || /request/i.test(payload.label || '');
  const isResponse = /resp/i.test(col) || /response/i.test(payload.label || '');

  const handleCopy = async (e) => {
    e.stopPropagation();
    try {
      await navigator.clipboard.writeText(formatted);
      setCopied(true);
      setTimeout(() => setCopied(false), 1800);
    } catch {
      // Clipboard API unavailable
    }
  };

  return (
    <Paper variant="outlined" sx={{ overflow: 'hidden', borderRadius: 1 }}>
      <Box
        onClick={() => setExpanded(prev => !prev)}
        sx={{
          px: 1.5,
          py: 1,
          bgcolor: 'action.hover',
          borderBottom: expanded ? '1px solid' : 'none',
          borderColor: 'divider',
          display: 'flex',
          justifyContent: 'space-between',
          alignItems: 'center',
          gap: 1,
          cursor: 'pointer',
          '&:hover': { bgcolor: 'action.selected' },
        }}
      >
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, minWidth: 0 }}>
          {expanded ? <ChevronDown size={14} /> : <ChevronRight size={14} />}
          <Terminal size={13} />
          <Typography variant="caption" sx={{ fontWeight: 600, fontFamily: 'monospace', fontSize: '0.75rem' }} noWrap>
            {payload.label || col}
          </Typography>
          {isRequest && (
            <Chip label="REQ" size="small" sx={{ height: 18, fontSize: '0.65rem', fontWeight: 600, bgcolor: 'rgba(37,99,235,0.1)', color: '#2563EB' }} />
          )}
          {isResponse && (
            <Chip label="RES" size="small" sx={{ height: 18, fontSize: '0.65rem', fontWeight: 600, bgcolor: 'rgba(124,58,237,0.1)', color: '#7C3AED' }} />
          )}
        </Box>
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.75, flexShrink: 0 }}>
          {payload.masked && <Chip label="Masked" size="small" color="info" sx={{ height: 18, fontSize: '0.65rem' }} />}
          {payload.validJson ? (
            <Chip label="JSON" size="small" icon={<CheckCircle2 size={10} />} color="success" variant="outlined" sx={{ height: 18, fontSize: '0.65rem' }} />
          ) : (
            <Chip label="Text" size="small" icon={<XCircle size={10} />} color="warning" variant="outlined" sx={{ height: 18, fontSize: '0.65rem' }} />
          )}
          <Tooltip title={copied ? 'Copied!' : 'Copy JSON'}>
            <Button
              size="small"
              variant="text"
              onClick={handleCopy}
              startIcon={copied ? <Check size={12} /> : <Copy size={12} />}
              sx={{ minWidth: 'auto', px: 0.75, py: 0.2, fontSize: '0.72rem', color: copied ? 'success.main' : 'text.secondary' }}
            >
              {copied ? 'Copied' : 'Copy'}
            </Button>
          </Tooltip>
        </Box>
      </Box>
      <Collapse in={expanded}>
        <Box
          component="pre"
          sx={{
            m: 0,
            p: 1.5,
            bgcolor: '#0F172A',
            color: '#E2E8F0',
            fontSize: '0.75rem',
            lineHeight: 1.5,
            fontFamily: '"JetBrains Mono", "Fira Code", monospace',
            overflowX: 'auto',
            maxHeight: 260,
          }}
        >
          {lines.map((line, i) => (
            <Box key={i} component="div" sx={{ whiteSpace: 'pre' }}>
              {highlightJsonLine(line)}
            </Box>
          ))}
        </Box>
      </Collapse>
    </Paper>
  );
};

export const JourneyExplorerPage = ({ onShowNotification }) => {
  const [journeys, setJourneys] = useState([]);
  const [selectedJourney, setSelectedJourney] = useState('');
  const [searchFields, setSearchFields] = useState([]);
  const [searchField, setSearchField] = useState('');
  const [searchOperator, setSearchOperator] = useState('EQUALS');
  const [searchValue, setSearchValue] = useState('');

  const [searching, setSearching] = useState(false);
  const [matches, setMatches] = useState([]);
  const [searchExecuted, setSearchExecuted] = useState(false);

  const [loadingJourney, setLoadingJourney] = useState(false);
  const [journeyData, setJourneyData] = useState(null);
  const [activeTab, setActiveTab] = useState('TIMELINE');
  const [expandedSources, setExpandedSources] = useState({});

  // Source grid state
  const [gridData, setGridData] = useState(null);
  const [gridPage, setGridPage] = useState(0);
  const [gridRowsPerPage, setGridRowsPerPage] = useState(25);
  const [loadingGrid, setLoadingGrid] = useState(false);

  // Detail & lazy payload drawer
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [selectedRecordMeta, setSelectedRecordMeta] = useState(null);
  const [recordDetail, setRecordDetail] = useState(null);
  const [loadingDetail, setLoadingDetail] = useState(false);
  const [payloads, setPayloads] = useState(null);
  const [loadingPayloads, setLoadingPayloads] = useState(false);

  useEffect(() => {
    fetch('/api/journeys')
      .then(r => r.json())
      .then(data => {
        const list = Array.isArray(data) ? data : [];
        setJourneys(list);
        if (list.length > 0) {
          setSelectedJourney(list[0].journeyCode);
        }
      })
      .catch(() => onShowNotification?.('Failed to load journeys', 'error'));
  }, []);

  useEffect(() => {
    if (!selectedJourney) return;
    setMatches([]);
    setJourneyData(null);
    setSearchExecuted(false);
    fetch(`/api/journeys/${encodeURIComponent(selectedJourney)}/search-fields`)
      .then(r => r.json())
      .then(fields => {
        const list = Array.isArray(fields) ? fields : [];
        setSearchFields(list);
        const def = list.find(f => f.default) || list[0];
        if (def) {
          setSearchField(def.column);
          setSearchOperator(def.operators?.[0] || 'EQUALS');
        }
      })
      .catch(() => setSearchFields([]));
  }, [selectedJourney]);

  const currentFieldCfg = searchFields.find(f => f.column === searchField);

  const handleSearch = async (e) => {
    if (e) e.preventDefault();
    if (!selectedJourney || !searchField || !searchValue.trim()) {
      onShowNotification?.('Select a journey, search field, and value.', 'warning');
      return;
    }
    setSearching(true);
    setSearchExecuted(true);
    setJourneyData(null);
    try {
      const res = await fetch(`/api/journeys/${encodeURIComponent(selectedJourney)}/search`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({
          field: searchField,
          operator: searchOperator,
          value: searchValue.trim(),
          page: 0,
          pageSize: 50
        })
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Search failed');
      const list = data.matches || [];
      setMatches(list);
      if (list.length === 1) {
        await openJourneyInstance(list[0].instanceRef);
      }
    } catch (err) {
      onShowNotification?.(err.message, 'error');
      setMatches([]);
    } finally {
      setSearching(false);
    }
  };

  const openJourneyInstance = async (instanceRef) => {
    setLoadingJourney(true);
    setActiveTab('TIMELINE');
    setExpandedSources({});
    setGridData(null);
    try {
      const res = await fetch(`/api/journeys/${encodeURIComponent(selectedJourney)}/instances/${encodeURIComponent(instanceRef)}`);
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Failed to reconstruct journey');
      setJourneyData(data);
    } catch (err) {
      onShowNotification?.(err.message, 'error');
    } finally {
      setLoadingJourney(false);
    }
  };

  const loadSourceGrid = async (sourceId, page = 0, size = gridRowsPerPage) => {
    if (!journeyData) return;
    setLoadingGrid(true);
    try {
      const res = await fetch(
        `/api/journeys/${encodeURIComponent(selectedJourney)}/instances/${encodeURIComponent(journeyData.instanceRef)}/sources/${encodeURIComponent(sourceId)}/records?page=${page}&size=${size}`
      );
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Failed to load source grid');
      setGridData(data);
    } catch (err) {
      onShowNotification?.(err.message, 'error');
    } finally {
      setLoadingGrid(false);
    }
  };

  const handleTabChange = (_, newTab) => {
    setActiveTab(newTab);
    if (newTab !== 'TIMELINE') {
      setGridPage(0);
      loadSourceGrid(newTab, 0, gridRowsPerPage);
    }
  };

  const openRecordInspector = async (sourceId, recordRef, title) => {
    if (!journeyData) return;
    setSelectedRecordMeta({ sourceId, recordRef, title });
    setRecordDetail(null);
    setPayloads(null);
    setDrawerOpen(true);
    setLoadingDetail(true);
    try {
      const res = await fetch(
        `/api/journeys/${encodeURIComponent(selectedJourney)}/instances/${encodeURIComponent(journeyData.instanceRef)}/sources/${encodeURIComponent(sourceId)}/records/${encodeURIComponent(recordRef)}?includePayloads=false`
      );
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Failed to load record details');
      setRecordDetail(data);
    } catch (err) {
      onShowNotification?.(err.message, 'error');
    } finally {
      setLoadingDetail(false);
    }
  };

  const handleLoadPayloads = async () => {
    if (!journeyData || !selectedRecordMeta) return;
    setLoadingPayloads(true);
    try {
      const res = await fetch(
        `/api/journeys/${encodeURIComponent(selectedJourney)}/instances/${encodeURIComponent(journeyData.instanceRef)}/sources/${encodeURIComponent(selectedRecordMeta.sourceId)}/records/${encodeURIComponent(selectedRecordMeta.recordRef)}/payload`
      );
      const data = await res.json();
      if (!res.ok) throw new Error(data.error || 'Failed to load payloads');
      setPayloads(data.payloads || {});
    } catch (err) {
      onShowNotification?.(err.message, 'error');
    } finally {
      setLoadingPayloads(false);
    }
  };

  const isStatusKey = (key) => /status|state/i.test(key);
  const isMonoKey = (key) => /id|ref|date|time|msisdn|caf/i.test(key);
  const isPrimarySummaryKey = (key) => /^(caf_id|caf_number|msisdn|form_status|status|circle_id)$/i.test(key);

  const summaryEntries = Object.entries(journeyData?.summary || {});
  const primarySummary = summaryEntries.filter(([k]) => isPrimarySummaryKey(k));
  const secondarySummary = summaryEntries.filter(([k]) => !isPrimarySummaryKey(k));

  const sortedTimeline = [...(journeyData?.timeline || [])].sort((a, b) => {
    if (!a.timestamp && !b.timestamp) return 0;
    if (!a.timestamp) return 1;
    if (!b.timestamp) return -1;
    return new Date(a.timestamp).getTime() - new Date(b.timestamp).getTime();
  });

  const groupedTimeline = sortedTimeline.reduce((acc, ev) => {
    const key = ev.sourceId || ev.sourceLabel || ev.eventId;
    let group = acc.find(g => g.sourceKey === key);
    if (!group) {
      group = {
        sourceKey: key,
        sourceId: ev.sourceId,
        sourceLabel: ev.sourceLabel || ev.sourceId,
        events: [],
      };
      acc.push(group);
    }
    group.events.push(ev);
    return acc;
  }, []);

  const toggleSourceGroup = (sourceKey) => {
    setExpandedSources(prev => ({ ...prev, [sourceKey]: !prev[sourceKey] }));
  };

  return (
    <Box sx={{ width: '100%', px: { xs: 2.5, md: 3.5 }, py: 3 }}>
      <PageHeader
        title="Journey Explorer"
        subtitle="Operational investigation across configured CAF, staging, and API audit sources."
        badge={journeyData ? `Config v${journeyData.configVersion}` : undefined}
        actions={
          journeyData && (
            <Button
              variant="outlined"
              size="small"
              startIcon={<RefreshCw size={14} />}
              onClick={() => openJourneyInstance(journeyData.instanceRef)}
            >
              Refresh Instance
            </Button>
          )
        }
      />

      {journeys.length === 0 && (
        <Alert severity="info" sx={{ mb: 2.5 }}>
          No active journeys configured yet. Open <b>Journey Studio</b> in the sidebar to create your first journey configuration.
        </Alert>
      )}

      {/* Search Toolbar */}
      <Paper
        component="form"
        onSubmit={handleSearch}
        variant="outlined"
        sx={{ p: 2, mb: 2.5 }}
      >
        <Box
          sx={{
            display: 'grid',
            gridTemplateColumns: {
              xs: '1fr',
              sm: 'repeat(2, 1fr)',
              lg: 'minmax(220px, 1.3fr) minmax(180px, 1fr) minmax(130px, 0.7fr) minmax(240px, 2fr) auto'
            },
            gap: 1.5,
            alignItems: 'center',
          }}
        >
          <FormControl size="small" fullWidth>
            <InputLabel>Journey</InputLabel>
            <Select label="Journey" value={selectedJourney} onChange={(e) => setSelectedJourney(e.target.value)}>
              {journeys.map(j => (
                <MenuItem key={j.journeyCode} value={j.journeyCode}>
                  {j.journeyName} ({j.journeyCode})
                </MenuItem>
              ))}
            </Select>
          </FormControl>

          <FormControl size="small" fullWidth>
            <InputLabel>Search Field</InputLabel>
            <Select
              label="Search Field"
              value={searchField}
              onChange={(e) => {
                const col = e.target.value;
                setSearchField(col);
                const cfg = searchFields.find(f => f.column === col);
                setSearchOperator(cfg?.operators?.[0] || 'EQUALS');
              }}
            >
              {searchFields.map(f => (
                <MenuItem key={f.column} value={f.column}>{f.label || f.column}</MenuItem>
              ))}
            </Select>
          </FormControl>

          <FormControl size="small" fullWidth>
            <InputLabel>Operator</InputLabel>
            <Select label="Operator" value={searchOperator} onChange={(e) => setSearchOperator(e.target.value)}>
              {(currentFieldCfg?.operators || ['EQUALS']).map(op => (
                <MenuItem key={op} value={op}>{op}</MenuItem>
              ))}
            </Select>
          </FormControl>

          <TextField
            size="small"
            fullWidth
            label="Search Value"
            value={searchValue}
            onChange={(e) => setSearchValue(e.target.value)}
            placeholder="e.g. 100501 or CAF-2026-001"
          />

          <Button
            type="submit"
            variant="contained"
            disabled={searching || !selectedJourney}
            startIcon={searching ? <CircularProgress size={14} color="inherit" /> : <Search size={15} />}
            sx={{ height: 40, px: 3, whiteSpace: 'nowrap' }}
          >
            {searching ? 'Searching...' : 'Search'}
          </Button>
        </Box>
      </Paper>

      {/* Initial / Empty State */}
      {!searchExecuted && !loadingJourney && !journeyData && (
        <EmptyState
          icon={Search}
          title="Investigate a Customer or CAF Journey"
          description="Select a configured journey and enter an identifier such as CAF_ID, MSISDN, or CAF_NUMBER to inspect its unified timeline and source records."
        />
      )}

      {searchExecuted && !loadingJourney && !journeyData && matches.length === 0 && !searching && (
        <EmptyState
          icon={AlertTriangle}
          title="No matching root records found"
          description={`No records matched ${searchField} ${searchOperator} "${searchValue}". Try broadening your operator or verifying the identifier.`}
        />
      )}

      {/* Multiple Root Matches Selection */}
      {matches.length > 1 && !journeyData && (
        <Paper variant="outlined" sx={{ mb: 3, overflow: 'hidden' }}>
          <Box sx={{ px: 2.5, py: 1.5, borderBottom: '1px solid', borderColor: 'divider', display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
              Matching Root Records ({matches.length})
            </Typography>
            <Typography variant="caption" color="text.secondary">
              Select a record to reconstruct its full timeline
            </Typography>
          </Box>
          <TableContainer>
            <Table size="small">
              <TableHead>
                <TableRow>
                  {Object.keys(matches[0].summary || {}).map(col => (
                    <TableCell key={col}>{col}</TableCell>
                  ))}
                  <TableCell align="right">Action</TableCell>
                </TableRow>
              </TableHead>
              <TableBody>
                {matches.map((m, idx) => (
                  <TableRow key={idx} hover sx={{ cursor: 'pointer' }} onClick={() => openJourneyInstance(m.instanceRef)}>
                    {Object.keys(matches[0].summary || {}).map(col => (
                      <TableCell key={col} sx={{ fontFamily: isMonoKey(col) ? 'monospace' : 'inherit' }}>
                        {isStatusKey(col) && m.summary?.[col] ? (
                          <StatusBadge status={String(m.summary[col])} />
                        ) : (
                          String(m.summary?.[col] ?? '—')
                        )}
                      </TableCell>
                    ))}
                    <TableCell align="right">
                      <Button size="small" variant="outlined">Inspect</Button>
                    </TableCell>
                  </TableRow>
                ))}
              </TableBody>
            </Table>
          </TableContainer>
        </Paper>
      )}

      {loadingJourney && (
        <Box sx={{ display: 'flex', justifyContent: 'center', alignItems: 'center', p: 8 }}>
          <CircularProgress size={32} />
        </Box>
      )}

      {journeyData && (
        <>
          {journeyData.partialResults && (
            <Alert severity="warning" icon={<AlertTriangle size={18} />} sx={{ mb: 2 }}>
              Partial results returned: one or more related sources failed or hit safety row limits.
            </Alert>
          )}

          {/* Structured Root Record Summary */}
          <Paper variant="outlined" sx={{ mb: 2.5, overflow: 'hidden' }}>
            <Box
              sx={{
                px: 2.5,
                py: 1.5,
                borderBottom: '1px solid',
                borderColor: 'divider',
                display: 'flex',
                justifyContent: 'space-between',
                alignItems: 'center',
                flexWrap: 'wrap',
                gap: 2,
              }}
            >
              <Box sx={{ display: 'flex', alignItems: 'center', gap: 2, flexWrap: 'wrap' }}>
                <Typography variant="h5" sx={{ fontSize: '15px', fontWeight: 600 }}>
                  {journeyData.journeyName}
                </Typography>
                {(primarySummary.length > 0 ? primarySummary : summaryEntries.slice(0, 4)).map(([k, v]) => (
                  <Box key={k} sx={{ display: 'flex', alignItems: 'center', gap: 0.75 }}>
                    <Typography variant="caption" color="text.secondary" sx={{ fontSize: '11px', fontWeight: 500 }}>
                      {k}:
                    </Typography>
                    {isStatusKey(k) && v ? (
                      <StatusBadge status={String(v)} />
                    ) : (
                      <Typography
                        variant="body2"
                        sx={{
                          fontSize: '13px',
                          fontWeight: 600,
                          fontFamily: isMonoKey(k) ? 'monospace' : 'inherit',
                        }}
                      >
                        {v !== null && v !== undefined ? String(v) : '—'}
                      </Typography>
                    )}
                  </Box>
                ))}
              </Box>
              <Typography variant="caption" color="text.secondary" sx={{ fontSize: '12px' }}>
                {journeyData.timeline?.length || 0} events · {(journeyData.sources || []).length} sources
              </Typography>
            </Box>

            {secondarySummary.length > 0 && (
              <Box
                sx={{
                  px: 2.5,
                  py: 1.25,
                  bgcolor: 'action.hover',
                  display: 'flex',
                  flexWrap: 'wrap',
                  columnGap: 3.5,
                  rowGap: 1,
                }}
              >
                {secondarySummary.map(([k, v]) => (
                  <Box key={k} sx={{ display: 'flex', alignItems: 'baseline', gap: 0.75 }}>
                    <Typography variant="caption" color="text.secondary" sx={{ fontSize: '11px', fontWeight: 500 }}>
                      {k}:
                    </Typography>
                    {isStatusKey(k) && v ? (
                      <StatusBadge status={String(v)} />
                    ) : (
                      <Typography
                        variant="body2"
                        sx={{
                          fontSize: '12.5px',
                          fontWeight: 500,
                          fontFamily: isMonoKey(k) ? 'monospace' : 'inherit',
                        }}
                      >
                        {v !== null && v !== undefined ? String(v) : '—'}
                      </Typography>
                    )}
                  </Box>
                ))}
              </Box>
            )}
          </Paper>

          {/* Tabs: Unified Timeline + Source Grids */}
          <Paper variant="outlined" sx={{ overflow: 'hidden' }}>
            <Tabs
              value={activeTab}
              onChange={handleTabChange}
              variant="scrollable"
              scrollButtons="auto"
              sx={{ borderBottom: '1px solid', borderColor: 'divider', px: 2, minHeight: 44 }}
            >
              <Tab
                value="TIMELINE"
                label={`Unified Timeline (${journeyData.timeline?.length || 0})`}
                icon={<Clock size={15} />}
                iconPosition="start"
                sx={{ minHeight: 44 }}
              />
              {(journeyData.sources || []).filter(s => s.gridEnabled).map(s => (
                <Tab
                  key={s.sourceId}
                  value={s.sourceId}
                  label={`${s.label} (${s.recordCount})`}
                  icon={<Database size={15} />}
                  iconPosition="start"
                  sx={{ minHeight: 44 }}
                />
              ))}
            </Tabs>

            {/* Unified Timeline — High-Density Operational Event Stream */}
            {activeTab === 'TIMELINE' && (
              <Box>
                {(!journeyData.timeline || journeyData.timeline.length === 0) ? (
                  <Box sx={{ p: 4 }}>
                    <EmptyState
                      icon={Clock}
                      title="No timeline events found"
                      description="No correlated events were found across the configured journey sources for this record."
                    />
                  </Box>
                ) : (
                  <Box>
                    {groupedTimeline.map((group, groupIdx) => {
                      const hasMultiple = group.events.length > 1;
                      const isExpanded = Boolean(expandedSources[group.sourceKey]);
                      const latestEv = group.events[group.events.length - 1];
                      const sourceMeta = (journeyData.sources || []).find(s => s.sourceId === group.sourceId);

                      const hasFailed = group.events.some(e => e.semanticStatus === 'FAILED');
                      const hasPending = group.events.some(e => e.semanticStatus === 'PENDING');
                      const hasSuccess = group.events.some(e => e.semanticStatus === 'SUCCESS');
                      const groupDotColor = hasFailed
                        ? '#EF4444'
                        : hasPending
                          ? '#F59E0B'
                          : hasSuccess
                            ? '#10B981'
                            : '#3B82F6';

                      const renderEventRow = (ev, idx, total, nested = false) => {
                        const statusForBadge = ev.rawStatus || ev.semanticStatus || 'INFO';
                        const dotColor =
                          ev.semanticStatus === 'FAILED' ? '#EF4444'
                            : ev.semanticStatus === 'SUCCESS' ? '#10B981'
                              : ev.semanticStatus === 'PENDING' ? '#F59E0B'
                                : '#3B82F6';

                        return (
                          <Box
                            key={ev.eventId}
                            onClick={() => openRecordInspector(ev.sourceId, ev.recordRef, ev.title)}
                            sx={{
                              px: nested ? 2.5 : 2.5,
                              pl: nested ? 5 : 2.5,
                              py: 1.35,
                              display: 'flex',
                              alignItems: { xs: 'flex-start', sm: 'center' },
                              justifyContent: 'space-between',
                              flexDirection: { xs: 'column', sm: 'row' },
                              gap: 1.5,
                              cursor: 'pointer',
                              bgcolor: nested ? 'action.hover' : 'transparent',
                              borderTop: nested ? '1px solid' : 'none',
                              borderColor: 'divider',
                              transition: 'background-color 0.12s ease',
                              '&:hover': { bgcolor: nested ? 'action.selected' : 'action.hover' },
                            }}
                          >
                            <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 1.5, minWidth: 0, flexGrow: 1 }}>
                              <Box
                                sx={{
                                  width: nested ? 7 : 8,
                                  height: nested ? 7 : 8,
                                  borderRadius: '50%',
                                  bgcolor: dotColor,
                                  mt: '6px',
                                  flexShrink: 0,
                                }}
                              />
                              <Box sx={{ minWidth: 0, flexGrow: 1 }}>
                                <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
                                  <Typography variant="body1" sx={{ fontSize: '13.5px', fontWeight: 600 }}>
                                    {ev.title}
                                  </Typography>
                                  {!nested && (
                                    <Button
                                      size="small"
                                      variant="outlined"
                                      startIcon={<Layers size={11} />}
                                      onClick={(e) => {
                                        e.stopPropagation();
                                        if (sourceMeta?.gridEnabled) {
                                          handleTabChange(null, ev.sourceId);
                                        } else {
                                          openRecordInspector(ev.sourceId, ev.recordRef, ev.title);
                                        }
                                      }}
                                      sx={{
                                        minHeight: 20,
                                        height: 20,
                                        px: 1,
                                        py: 0,
                                        fontSize: '11px',
                                        fontWeight: 500,
                                        borderColor: 'divider',
                                        color: 'text.secondary',
                                      }}
                                    >
                                      {ev.sourceLabel} · {sourceMeta?.recordCount || 1} {((sourceMeta?.recordCount || 1) === 1) ? 'entry' : 'entries'}
                                    </Button>
                                  )}
                                </Box>

                                <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, flexWrap: 'wrap', mt: 0.4 }}>
                                  {nested && (
                                    <Typography variant="caption" color="text.secondary" sx={{ fontSize: '12px', fontWeight: 500 }}>
                                      {ev.sourceLabel}
                                    </Typography>
                                  )}
                                  {ev.description && (
                                    <Typography variant="caption" color="text.secondary" sx={{ fontSize: '12px' }}>
                                      {nested ? `· ${ev.description}` : ev.description}
                                    </Typography>
                                  )}
                                  {ev.summaryFields && Object.entries(ev.summaryFields).map(([fk, fv], fIdx) => (
                                    <Typography
                                      key={fk}
                                      variant="caption"
                                      color="text.secondary"
                                      sx={{ fontSize: '12px', fontFamily: isMonoKey(fk) ? 'monospace' : 'inherit' }}
                                    >
                                      {(nested || ev.description || fIdx > 0) ? '· ' : ''}{fk}:{' '}
                                      <Box component="span" sx={{ color: 'text.primary' }}>{fv !== null && fv !== undefined ? String(fv) : '—'}</Box>
                                    </Typography>
                                  ))}
                                </Box>
                              </Box>
                            </Box>

                            <Box
                              sx={{
                                display: 'flex',
                                alignItems: 'center',
                                gap: 1.5,
                                flexShrink: 0,
                                pl: { xs: 2.5, sm: 0 },
                              }}
                            >
                              {ev.rawStatus && <StatusBadge status={statusForBadge} />}
                              {ev.undated && <StatusBadge status="PENDING" label="Undated" />}
                              <Typography variant="caption" color="text.secondary" sx={{ fontFamily: 'monospace', fontSize: '12px' }}>
                                {formatTimestamp(ev.timestamp)}
                              </Typography>
                              <Button
                                size="small"
                                variant="text"
                                startIcon={<Eye size={13} />}
                                sx={{ minWidth: 'auto', px: 1, py: 0.25, fontSize: '12px', color: 'text.secondary', '&:hover': { color: 'primary.main' } }}
                              >
                                Inspect
                              </Button>
                            </Box>
                          </Box>
                        );
                      };

                      return (
                        <Box
                          key={group.sourceKey}
                          sx={{
                            borderBottom: groupIdx < groupedTimeline.length - 1 ? '1px solid' : 'none',
                            borderColor: 'divider',
                          }}
                        >
                          {!hasMultiple ? (
                            renderEventRow(group.events[0], 0, 1, false)
                          ) : (
                            <>
                              {/* Accordion Header Row for Multi-Entry Source */}
                              <Box
                                onClick={() => toggleSourceGroup(group.sourceKey)}
                                sx={{
                                  px: 2.5,
                                  py: 1.5,
                                  display: 'flex',
                                  alignItems: { xs: 'flex-start', sm: 'center' },
                                  justifyContent: 'space-between',
                                  flexDirection: { xs: 'column', sm: 'row' },
                                  gap: 1.5,
                                  cursor: 'pointer',
                                  transition: 'background-color 0.12s ease',
                                  '&:hover': { bgcolor: 'action.hover' },
                                }}
                              >
                                <Box sx={{ display: 'flex', alignItems: 'flex-start', gap: 1.5, minWidth: 0, flexGrow: 1 }}>
                                  <Box
                                    sx={{
                                      width: 8,
                                      height: 8,
                                      borderRadius: '50%',
                                      bgcolor: groupDotColor,
                                      mt: '6px',
                                      flexShrink: 0,
                                    }}
                                  />
                                  <Box sx={{ minWidth: 0, flexGrow: 1 }}>
                                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, flexWrap: 'wrap' }}>
                                      <Typography variant="body1" sx={{ fontSize: '13.5px', fontWeight: 600 }}>
                                        {group.sourceLabel}
                                      </Typography>
                                      <Button
                                        size="small"
                                        variant="outlined"
                                        startIcon={<Layers size={11} />}
                                        endIcon={isExpanded ? <ChevronDown size={13} /> : <ChevronRight size={13} />}
                                        onClick={(e) => {
                                          e.stopPropagation();
                                          toggleSourceGroup(group.sourceKey);
                                        }}
                                        sx={{
                                          minHeight: 22,
                                          height: 22,
                                          px: 1,
                                          py: 0,
                                          fontSize: '11px',
                                          fontWeight: 500,
                                          borderColor: isExpanded ? 'primary.main' : 'divider',
                                          color: isExpanded ? 'primary.main' : 'text.secondary',
                                        }}
                                      >
                                        {group.events.length} entries
                                      </Button>
                                    </Box>
                                    <Typography variant="caption" color="text.secondary" sx={{ fontSize: '12px', display: 'block', mt: 0.4 }}>
                                      Latest: {latestEv.title}
                                      {latestEv.description ? ` · ${latestEv.description}` : ''}
                                    </Typography>
                                  </Box>
                                </Box>

                                <Box
                                  sx={{
                                    display: 'flex',
                                    alignItems: 'center',
                                    gap: 1.5,
                                    flexShrink: 0,
                                    pl: { xs: 2.5, sm: 0 },
                                  }}
                                >
                                  {(latestEv.rawStatus || latestEv.semanticStatus) && (
                                    <StatusBadge status={latestEv.rawStatus || latestEv.semanticStatus} />
                                  )}
                                  <Typography variant="caption" color="text.secondary" sx={{ fontFamily: 'monospace', fontSize: '12px' }}>
                                    {formatTimestamp(latestEv.timestamp)}
                                  </Typography>
                                  <Button
                                    size="small"
                                    variant="text"
                                    endIcon={isExpanded ? <ChevronDown size={13} /> : <ChevronRight size={13} />}
                                    sx={{ minWidth: 'auto', px: 1, py: 0.25, fontSize: '12px', color: 'text.secondary' }}
                                  >
                                    {isExpanded ? 'Collapse' : 'Expand'}
                                  </Button>
                                </Box>
                              </Box>

                              {/* Accordion Body: All Entries Under Same Source Row */}
                              <Collapse in={isExpanded} unmountOnExit>
                                <Box sx={{ borderLeft: '2px solid', borderColor: 'primary.main', ml: 3 }}>
                                  {group.events.map((ev, idx) => renderEventRow(ev, idx, group.events.length, true))}
                                </Box>
                              </Collapse>
                            </>
                          )}
                        </Box>
                      );
                    })}
                  </Box>
                )}
              </Box>
            )}

            {/* Source Grid Tab */}
            {activeTab !== 'TIMELINE' && (
              <Box>
                {loadingGrid ? (
                  <Box sx={{ display: 'flex', justifyContent: 'center', p: 5 }}>
                    <CircularProgress size={28} />
                  </Box>
                ) : gridData?.error ? (
                  <Box sx={{ p: 2.5 }}>
                    <Alert severity="error">{gridData.error}</Alert>
                  </Box>
                ) : (
                  <>
                    <TableContainer sx={{ overflowX: 'auto' }}>
                      <Table size="small" sx={{ minWidth: 650 }}>
                        <TableHead>
                          <TableRow>
                            {Object.keys(gridData?.records?.[0]?.fields || {}).map(col => (
                              <TableCell key={col} sx={{ whiteSpace: 'nowrap' }}>{col}</TableCell>
                            ))}
                            <TableCell align="right" sx={{ whiteSpace: 'nowrap' }}>Inspect</TableCell>
                          </TableRow>
                        </TableHead>
                        <TableBody>
                          {(gridData?.records || []).length === 0 ? (
                            <TableRow>
                              <TableCell colSpan={12} align="center" sx={{ py: 4, color: 'text.secondary' }}>
                                No records in this source.
                              </TableCell>
                            </TableRow>
                          ) : (
                            gridData.records.map((rec, idx) => (
                              <TableRow
                                key={idx}
                                hover
                                sx={{ cursor: 'pointer' }}
                                onClick={() => openRecordInspector(activeTab, rec.recordRef, `${activeTab} Record`)}
                              >
                                {Object.keys(gridData.records[0].fields || {}).map(col => {
                                  const val = rec.fields?.[col];
                                  return (
                                    <TableCell
                                      key={col}
                                      sx={{
                                        fontFamily: isMonoKey(col) ? 'monospace' : 'inherit',
                                        whiteSpace: 'nowrap',
                                        maxWidth: 260,
                                        overflow: 'hidden',
                                        textOverflow: 'ellipsis',
                                      }}
                                    >
                                      {isStatusKey(col) && val ? (
                                        <StatusBadge status={String(val)} />
                                      ) : (
                                        val !== null && val !== undefined ? String(val) : '—'
                                      )}
                                    </TableCell>
                                  );
                                })}
                                <TableCell align="right">
                                  <IconButton size="small" aria-label="Inspect record">
                                    <Eye size={15} />
                                  </IconButton>
                                </TableCell>
                              </TableRow>
                            ))
                          )}
                        </TableBody>
                      </Table>
                    </TableContainer>
                    <TablePagination
                      component="div"
                      count={gridData?.totalElements || 0}
                      page={gridPage}
                      onPageChange={(_, p) => { setGridPage(p); loadSourceGrid(activeTab, p, gridRowsPerPage); }}
                      rowsPerPage={gridRowsPerPage}
                      onRowsPerPageChange={(e) => {
                        const sz = parseInt(e.target.value, 10);
                        setGridRowsPerPage(sz);
                        setGridPage(0);
                        loadSourceGrid(activeTab, 0, sz);
                      }}
                    />
                  </>
                )}
              </Box>
            )}
          </Paper>
        </>
      )}

      {/* Record & Lazy Payload Inspector Modal */}
      <Dialog
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        maxWidth="md"
        fullWidth
        scroll="paper"
        slotProps={{
          paper: {
            sx: {
              maxHeight: '88vh',
              borderRadius: 2,
            }
          }
        }}
      >
        {/* Sticky Modal Header */}
        <DialogTitle
          sx={{
            px: 3,
            py: 2,
            borderBottom: '1px solid',
            borderColor: 'divider',
            display: 'flex',
            justifyContent: 'space-between',
            alignItems: 'flex-start',
            gap: 2,
          }}
        >
          <Box sx={{ minWidth: 0 }}>
            <Typography variant="h6" sx={{ fontWeight: 600, fontSize: '1rem', lineHeight: 1.3 }}>
              {selectedRecordMeta?.title || 'Record Details'}
            </Typography>
            <Box sx={{ display: 'flex', alignItems: 'center', gap: 1, mt: 0.5, flexWrap: 'wrap' }}>
              <Chip label={selectedRecordMeta?.sourceId} size="small" variant="outlined" sx={{ height: 20, fontSize: '11px', fontWeight: 500 }} />
              {selectedRecordMeta?.recordRef && (
                <Typography variant="caption" color="text.secondary" sx={{ fontFamily: 'monospace', fontSize: '12px' }}>
                  {selectedRecordMeta.recordRef}
                </Typography>
              )}
            </Box>
          </Box>
          <IconButton size="small" onClick={() => setDrawerOpen(false)} aria-label="Close modal">
            <X size={18} />
          </IconButton>
        </DialogTitle>

        {/* Scrollable Body */}
        <DialogContent sx={{ p: 3, display: 'flex', flexDirection: 'column', gap: 2.5 }}>
          {loadingDetail ? (
            <Box sx={{ display: 'flex', justifyContent: 'center', p: 5 }}>
              <CircularProgress size={28} />
            </Box>
          ) : recordDetail && (
            <>
              <Box>
                <Typography
                  variant="caption"
                  color="text.secondary"
                  sx={{ display: 'block', fontWeight: 600, fontSize: '11px', textTransform: 'uppercase', letterSpacing: '0.05em', mb: 1 }}
                >
                  Record Fields
                </Typography>
                <Paper variant="outlined" sx={{ overflow: 'hidden' }}>
                  {Object.entries(recordDetail.fields || {}).map(([k, v], idx, arr) => (
                    <Box
                      key={k}
                      sx={{
                        px: 2,
                        py: 1.1,
                        display: 'flex',
                        justifyContent: 'space-between',
                        alignItems: 'baseline',
                        gap: 2,
                        borderBottom: idx < arr.length - 1 ? '1px solid' : 'none',
                        borderColor: 'divider',
                      }}
                    >
                      <Typography
                        variant="caption"
                        color="text.secondary"
                        sx={{ fontWeight: 500, fontSize: '12px', flexShrink: 0 }}
                      >
                        {k}
                      </Typography>
                      {isStatusKey(k) && v ? (
                        <StatusBadge status={String(v)} />
                      ) : (
                        <Typography
                          variant="body2"
                          sx={{
                            fontWeight: 500,
                            fontSize: '13px',
                            fontFamily: isMonoKey(k) ? 'monospace' : 'inherit',
                            textAlign: 'right',
                            wordBreak: 'break-word',
                          }}
                        >
                          {v !== null && v !== undefined ? String(v) : '—'}
                        </Typography>
                      )}
                    </Box>
                  ))}
                </Paper>
              </Box>

              <Divider />

              <Box sx={{ display: 'flex', flexDirection: 'column', gap: 1.5 }}>
                <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1 }}>
                  <Box>
                    <Typography variant="subtitle2" sx={{ fontWeight: 600, fontSize: '14px' }}>
                      Request & Response Payloads
                    </Typography>
                    <Typography variant="caption" color="text.secondary" sx={{ fontSize: '12px' }}>
                      Loaded lazily on demand
                    </Typography>
                  </Box>
                  <Button
                    variant={payloads ? 'outlined' : 'contained'}
                    size="small"
                    startIcon={loadingPayloads ? <CircularProgress size={13} color="inherit" /> : <FileJson size={14} />}
                    onClick={handleLoadPayloads}
                    disabled={loadingPayloads}
                  >
                    {loadingPayloads ? 'Loading...' : payloads ? 'Reload Payloads' : 'Load Payloads'}
                  </Button>
                </Box>

                {payloads && Object.keys(payloads).length === 0 && (
                  <Alert severity="info" variant="outlined">
                    No CLOB or JSON payload columns configured on this source.
                  </Alert>
                )}

                {payloads && Object.entries(payloads).map(([col, p]) => (
                  <JsonPayloadBlock key={col} col={col} payload={p} />
                ))}
              </Box>
            </>
          )}
        </DialogContent>
      </Dialog>
    </Box>
  );
};
