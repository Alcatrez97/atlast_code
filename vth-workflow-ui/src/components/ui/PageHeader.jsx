import React from 'react';
import { Box, IconButton, Typography } from '@mui/material';
import { ArrowLeft } from 'lucide-react';

/**
 * Consistent full-width page header across all Atlas modules.
 */
export const PageHeader = ({ title, subtitle, onBack, actions, badge }) => {
  return (
    <Box
      sx={{
        display: 'flex',
        flexWrap: 'wrap',
        justifyContent: 'space-between',
        alignItems: 'center',
        gap: 2,
        mb: 3,
        pb: 2,
        borderBottom: '1px solid',
        borderColor: 'divider',
      }}
    >
      <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, minWidth: 0 }}>
        {onBack && (
          <IconButton
            onClick={onBack}
            size="small"
            aria-label="Go back"
            sx={{
              border: '1px solid',
              borderColor: 'divider',
              borderRadius: '6px',
              width: 32,
              height: 32,
              color: 'text.secondary',
              '&:hover': { color: 'text.primary', bgcolor: 'action.hover' },
            }}
          >
            <ArrowLeft size={15} />
          </IconButton>
        )}
        <Box sx={{ minWidth: 0 }}>
          <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, flexWrap: 'wrap' }}>
            <Typography variant="h2" sx={{ fontSize: '22px', fontWeight: 600, lineHeight: 1.25 }}>
              {title}
            </Typography>
            {badge}
          </Box>
          {subtitle && (
            <Typography variant="body2" color="text.secondary" sx={{ mt: 0.5, fontSize: '13px' }}>
              {subtitle}
            </Typography>
          )}
        </Box>
      </Box>

      {actions && (
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, flexWrap: 'wrap' }}>
          {actions}
        </Box>
      )}
    </Box>
  );
};
