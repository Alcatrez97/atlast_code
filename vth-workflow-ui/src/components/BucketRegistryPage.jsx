import React, { useEffect, useState } from 'react';
import {
  Box, Button, Card, Chip, CircularProgress, Divider, IconButton, Tooltip, Typography
} from '@mui/material';
import { Clock, Edit2, Layers, Plus, Trash2, Users } from 'lucide-react';
import { useWorkflowStore } from '../store/workflowStore.js';
import { BucketFormDrawer } from './BucketFormDrawer';
import { EmptyState, PageHeader, SearchToolbar, StatusBadge } from './ui';

const getOutcomeColor = (name = '') => {
  const n = name.toLowerCase();
  if (n.includes('accept') || n.includes('approve') || n.includes('success')) return 'success';
  if (n.includes('reject') || n.includes('deny') || n.includes('fail')) return 'error';
  if (n.includes('park') || n.includes('hold') || n.includes('defer')) return 'warning';
  return 'default';
};

export const BucketRegistryPage = ({ onShowNotification }) => {
  const { goBack, showConfirm } = useWorkflowStore();
  const [buckets, setBuckets] = useState([]);
  const [loading, setLoading] = useState(false);
  const [search, setSearch] = useState('');
  const [drawerOpen, setDrawerOpen] = useState(false);
  const [selectedBucket, setSelectedBucket] = useState(null);

  const fetchBuckets = async () => {
    setLoading(true);
    try {
      const res = await fetch('/api/buckets');
      if (!res.ok) throw new Error('Failed to fetch buckets');
      const data = await res.json();
      setBuckets(Array.isArray(data) ? data : []);
    } catch (err) {
      onShowNotification(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    fetchBuckets();
  }, []);

  const handleDelete = async (id, e) => {
    e.stopPropagation();
    const isConfirmed = await showConfirm({
      title: 'Delete Bucket Entry',
      message: 'Are you sure you want to delete this bucket entry? Workflows referencing this bucketId may fail.',
      confirmText: 'Delete Bucket',
      cancelText: 'Cancel',
      severity: 'error'
    });
    if (!isConfirmed) return;
    try {
      const res = await fetch(`/api/buckets/${id}`, { method: 'DELETE' });
      if (!res.ok) throw new Error('Failed to delete bucket');
      onShowNotification('Bucket deleted from registry', 'success');
      await fetchBuckets();
    } catch (err) {
      onShowNotification(err.message, 'error');
    }
  };

  const handleEdit = (bucket) => {
    setSelectedBucket(bucket);
    setDrawerOpen(true);
  };

  const handleCreateNew = () => {
    setSelectedBucket(null);
    setDrawerOpen(true);
  };

  const q = (search || '').trim().toLowerCase();
  const filtered = !q ? buckets : buckets.filter(b =>
    b.bucketCode?.toLowerCase().includes(q) ||
    b.bucketName?.toLowerCase().includes(q) ||
    b.description?.toLowerCase().includes(q) ||
    b.ownerGroup?.toLowerCase().includes(q)
  );

  return (
    <Box sx={{ width: '100%', px: { xs: 2.5, md: 3.5 }, py: 3 }}>
      <PageHeader
        title="Bucket Registry"
        subtitle="Configure operational queues, SLA thresholds, owner groups, and resolution outcomes."
        badge={`${buckets.length} registered`}
        onBack={goBack}
        actions={
          <Button
            variant="contained"
            startIcon={<Plus size={16} />}
            onClick={handleCreateNew}
          >
            Register Bucket
          </Button>
        }
      />

      <SearchToolbar
        value={search}
        onChange={(e) => setSearch(e.target.value)}
        placeholder="Filter by bucket code, name, description, or owner group..."
        rightSlot={
          <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 600, px: 1 }}>
            Showing {filtered.length} of {buckets.length}
          </Typography>
        }
      />

      {loading ? (
        <Box sx={{ display: 'flex', justifyContent: 'center', p: 8 }}>
          <CircularProgress size={32} />
        </Box>
      ) : filtered.length === 0 ? (
        <EmptyState
          icon={Layers}
          title={search ? 'No matching buckets' : 'No buckets registered'}
          description={
            search
              ? `No buckets matched "${search}". Clear your search filter to view all registered buckets.`
              : 'Create your first operational bucket to route manual review or exception tasks.'
          }
          action={
            !search && (
              <Button variant="contained" startIcon={<Plus size={16} />} onClick={handleCreateNew}>
                Register Bucket
              </Button>
            )
          }
        />
      ) : (
        <Box
          sx={{
            display: 'grid',
            gridTemplateColumns: {
              xs: '1fr',
              sm: 'repeat(2, 1fr)',
              lg: 'repeat(3, 1fr)',
              xl: 'repeat(4, 1fr)',
            },
            gap: 2,
            alignItems: 'stretch',
          }}
        >
          {filtered.map((b) => {
            const outcomes = b.possibleOutcomes && b.possibleOutcomes.length > 0
              ? b.possibleOutcomes
              : [{ name: 'Accept' }, { name: 'Reject' }];

            return (
              <Card
                key={b.id}
                onClick={() => handleEdit(b)}
                sx={{
                  display: 'flex',
                  flexDirection: 'column',
                  justifyContent: 'space-between',
                  cursor: 'pointer',
                  transition: 'border-color 0.15s ease, box-shadow 0.15s ease',
                  '&:hover': {
                    borderColor: 'primary.main',
                  },
                }}
              >
                <Box sx={{ p: 2 }}>
                  {/* Header Row: Code + Priority + Actions */}
                  <Box sx={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 1, mb: 1 }}>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.75, minWidth: 0 }}>
                      <Typography
                        variant="caption"
                        sx={{
                          fontFamily: 'monospace',
                          fontWeight: 700,
                          color: 'primary.main',
                          bgcolor: 'rgba(237, 27, 36, 0.08)',
                          px: 0.75,
                          py: 0.25,
                          borderRadius: 1,
                        }}
                        noWrap
                      >
                        {b.bucketCode}
                      </Typography>
                      {b.priority && <StatusBadge status={b.priority} />}
                      {!b.active && <StatusBadge status="FAILED" label="SUSPENDED" />}
                    </Box>

                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.25, flexShrink: 0 }}>
                      <Tooltip title="Edit bucket">
                        <IconButton
                          size="small"
                          onClick={(e) => { e.stopPropagation(); handleEdit(b); }}
                          sx={{ color: 'text.secondary', '&:hover': { color: 'text.primary' } }}
                        >
                          <Edit2 size={14} />
                        </IconButton>
                      </Tooltip>
                      <Tooltip title="Delete bucket">
                        <IconButton
                          size="small"
                          onClick={(e) => handleDelete(b.id, e)}
                          sx={{ color: 'text.secondary', '&:hover': { color: 'error.main' } }}
                        >
                          <Trash2 size={14} />
                        </IconButton>
                      </Tooltip>
                    </Box>
                  </Box>

                  {/* Name & Description */}
                  <Typography variant="subtitle1" sx={{ fontWeight: 700, fontSize: '0.95rem', lineHeight: 1.3, mb: 0.5 }}>
                    {b.bucketName}
                  </Typography>
                  <Typography
                    variant="body2"
                    color="text.secondary"
                    sx={{
                      fontSize: '0.8125rem',
                      lineHeight: 1.45,
                      display: '-webkit-box',
                      WebkitLineClamp: 2,
                      WebkitBoxOrient: 'vertical',
                      overflow: 'hidden',
                      mb: 1.5,
                      minHeight: '2.35em',
                    }}
                  >
                    {b.description || 'No description provided.'}
                  </Typography>

                  {/* Category + Outcomes */}
                  <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.5, alignItems: 'center' }}>
                    {b.category && (
                      <Chip
                        label={b.category}
                        size="small"
                        variant="outlined"
                        sx={{ height: 20, fontSize: '0.68rem', fontWeight: 600 }}
                      />
                    )}
                    {outcomes.map((o) => (
                      <Chip
                        key={o.name}
                        label={o.name}
                        size="small"
                        color={getOutcomeColor(o.name)}
                        variant="outlined"
                        sx={{ height: 20, fontSize: '0.68rem', fontWeight: 600 }}
                      />
                    ))}
                  </Box>
                </Box>

                {/* Footer Metadata Bar: SLA + Owner */}
                <Box>
                  <Divider />
                  <Box
                    sx={{
                      px: 2,
                      py: 1.25,
                      display: 'flex',
                      justifyContent: 'space-between',
                      alignItems: 'center',
                      gap: 1.5,
                      bgcolor: 'action.hover',
                    }}
                  >
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.75 }}>
                      <Clock size={13} />
                      <Typography variant="caption" color="text.secondary">
                        SLA:{' '}
                        <Box component="span" sx={{ fontWeight: 700, color: 'text.primary', fontFamily: 'monospace' }}>
                          {b.slaHours ? `${b.slaHours}h` : 'N/A'}
                        </Box>
                      </Typography>
                    </Box>
                    <Box sx={{ display: 'flex', alignItems: 'center', gap: 0.75, minWidth: 0 }}>
                      <Users size={13} />
                      <Typography variant="caption" color="text.secondary" noWrap>
                        Owner:{' '}
                        <Box component="span" sx={{ fontWeight: 700, color: 'text.primary' }}>
                          {b.ownerGroup || 'Unassigned'}
                        </Box>
                      </Typography>
                    </Box>
                  </Box>
                </Box>
              </Card>
            );
          })}
        </Box>
      )}

      <BucketFormDrawer
        open={drawerOpen}
        bucket={selectedBucket}
        onClose={() => setDrawerOpen(false)}
        onRefresh={fetchBuckets}
        onShowNotification={onShowNotification}
      />
    </Box>
  );
};
