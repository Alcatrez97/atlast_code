import React from 'react';
import { Box, InputBase, Paper } from '@mui/material';
import { Search } from 'lucide-react';

/**
 * Compact horizontal search & filter toolbar.
 */
export const SearchToolbar = ({ value, onChange, placeholder = 'Search...', rightSlot, leftSlot, sx }) => {
  return (
    <Paper
      variant="outlined"
      sx={{
        px: 2,
        py: 1,
        mb: 2.5,
        display: 'flex',
        flexWrap: 'wrap',
        alignItems: 'center',
        gap: 1.5,
        borderRadius: '8px',
        bgcolor: 'background.paper',
        ...sx,
      }}
    >
      {leftSlot}
      <Box
        sx={{
          display: 'flex',
          alignItems: 'center',
          flex: 1,
          minWidth: 220,
          gap: 1.5,
        }}
      >
        <Search size={15} style={{ opacity: 0.55, flexShrink: 0 }} />
        <InputBase
          fullWidth
          value={value}
          onChange={onChange}
          placeholder={placeholder}
          sx={{ fontSize: '13px', color: 'text.primary' }}
        />
      </Box>
      {rightSlot && (
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 1.5, flexWrap: 'wrap' }}>
          {rightSlot}
        </Box>
      )}
    </Paper>
  );
};
