import React from 'react';
import { Chip } from '@mui/material';

const STATUS_MAP = {
  SUCCESS: { bg: 'rgba(5, 150, 105, 0.12)', color: '#059669', border: 'rgba(5, 150, 105, 0.28)' },
  COMPLETED: { bg: 'rgba(5, 150, 105, 0.12)', color: '#059669', border: 'rgba(5, 150, 105, 0.28)' },
  APPROVED: { bg: 'rgba(5, 150, 105, 0.12)', color: '#059669', border: 'rgba(5, 150, 105, 0.28)' },
  PUBLISHED: { bg: 'rgba(5, 150, 105, 0.12)', color: '#059669', border: 'rgba(5, 150, 105, 0.28)' },
  ACCEPT: { bg: 'rgba(5, 150, 105, 0.12)', color: '#059669', border: 'rgba(5, 150, 105, 0.28)' },
  ACTIVE: { bg: 'rgba(5, 150, 105, 0.12)', color: '#059669', border: 'rgba(5, 150, 105, 0.28)' },
  VERIFIED: { bg: 'rgba(5, 150, 105, 0.12)', color: '#059669', border: 'rgba(5, 150, 105, 0.28)' },

  FAILED: { bg: 'rgba(220, 38, 38, 0.12)', color: '#DC2626', border: 'rgba(220, 38, 38, 0.28)' },
  ERROR: { bg: 'rgba(220, 38, 38, 0.12)', color: '#DC2626', border: 'rgba(220, 38, 38, 0.28)' },
  REJECTED: { bg: 'rgba(220, 38, 38, 0.12)', color: '#DC2626', border: 'rgba(220, 38, 38, 0.28)' },
  REJECT: { bg: 'rgba(220, 38, 38, 0.12)', color: '#DC2626', border: 'rgba(220, 38, 38, 0.28)' },
  TERMINATED: { bg: 'rgba(220, 38, 38, 0.12)', color: '#DC2626', border: 'rgba(220, 38, 38, 0.28)' },
  CRITICAL: { bg: 'rgba(220, 38, 38, 0.12)', color: '#DC2626', border: 'rgba(220, 38, 38, 0.28)' },
  DELETED: { bg: 'rgba(220, 38, 38, 0.12)', color: '#DC2626', border: 'rgba(220, 38, 38, 0.28)' },

  PENDING: { bg: 'rgba(217, 119, 6, 0.12)', color: '#D97706', border: 'rgba(217, 119, 6, 0.28)' },
  WAITING: { bg: 'rgba(217, 119, 6, 0.12)', color: '#D97706', border: 'rgba(217, 119, 6, 0.28)' },
  REVIEW: { bg: 'rgba(217, 119, 6, 0.12)', color: '#D97706', border: 'rgba(217, 119, 6, 0.28)' },
  IN_REVIEW: { bg: 'rgba(217, 119, 6, 0.12)', color: '#D97706', border: 'rgba(217, 119, 6, 0.28)' },
  HIGH: { bg: 'rgba(217, 119, 6, 0.12)', color: '#D97706', border: 'rgba(217, 119, 6, 0.28)' },
  PARK: { bg: 'rgba(217, 119, 6, 0.12)', color: '#D97706', border: 'rgba(217, 119, 6, 0.28)' },
  STAGED: { bg: 'rgba(217, 119, 6, 0.12)', color: '#D97706', border: 'rgba(217, 119, 6, 0.28)' },

  RUNNING: { bg: 'rgba(37, 99, 235, 0.12)', color: '#2563EB', border: 'rgba(37, 99, 235, 0.28)' },
  IN_PROGRESS: { bg: 'rgba(37, 99, 235, 0.12)', color: '#2563EB', border: 'rgba(37, 99, 235, 0.28)' },
  MEDIUM: { bg: 'rgba(37, 99, 235, 0.12)', color: '#2563EB', border: 'rgba(37, 99, 235, 0.28)' },
  INFO: { bg: 'rgba(37, 99, 235, 0.12)', color: '#2563EB', border: 'rgba(37, 99, 235, 0.28)' },

  DRAFT: { bg: 'rgba(100, 116, 139, 0.12)', color: '#64748B', border: 'rgba(100, 116, 139, 0.24)' },
  LOW: { bg: 'rgba(100, 116, 139, 0.12)', color: '#64748B', border: 'rgba(100, 116, 139, 0.24)' },
  ARCHIVED: { bg: 'rgba(100, 116, 139, 0.12)', color: '#64748B', border: 'rgba(100, 116, 139, 0.24)' },
};

function resolveTone(status) {
  if (!status) return STATUS_MAP.DRAFT;
  const upper = String(status).toUpperCase().trim();
  if (STATUS_MAP[upper]) return STATUS_MAP[upper];
  if (upper.includes('FAIL') || upper.includes('REJ') || upper.includes('ERR')) return STATUS_MAP.FAILED;
  if (upper.includes('SUCC') || upper.includes('COMP') || upper.includes('ACCEPT') || upper.includes('APPROV')) return STATUS_MAP.SUCCESS;
  if (upper.includes('PEND') || upper.includes('WAIT') || upper.includes('STAG')) return STATUS_MAP.PENDING;
  return STATUS_MAP.DRAFT;
}

export const StatusBadge = ({ status, label, sx }) => {
  const tone = resolveTone(status);
  return (
    <Chip
      size="small"
      label={label || status || '—'}
      sx={{
        bgcolor: tone.bg,
        color: tone.color,
        border: `1px solid ${tone.border}`,
        fontWeight: 600,
        fontSize: '11px',
        height: 22,
        borderRadius: '4px',
        letterSpacing: '0.02em',
        ...sx,
      }}
    />
  );
};
