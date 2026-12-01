import React from 'react';
import { Box, Typography } from '@mui/material';

export const EmptyState = ({ icon: Icon, title, description, action }) => {
  return (
    <Box
      sx={{
        py: 10,
        px: 6,
        border: '1px dashed',
        borderColor: 'divider',
        borderRadius: '8px',
        bgcolor: 'background.paper',
        display: 'flex',
        flexDirection: 'column',
        alignItems: 'center',
        textAlign: 'center',
        gap: 2,
      }}
    >
      {Icon && (
        <Box sx={{ color: 'text.secondary', opacity: 0.6, mb: 1 }}>
          <Icon size={28} />
        </Box>
      )}
      <Typography variant="h5" sx={{ fontWeight: 600 }}>
        {title}
      </Typography>
      {description && (
        <Typography variant="body2" color="text.secondary" sx={{ maxWidth: 460 }}>
          {description}
        </Typography>
      )}
      {action && <Box sx={{ mt: 2 }}>{action}</Box>}
    </Box>
  );
};
