import React from 'react';
import {
  AppBar, Toolbar, Typography, Box, Select, MenuItem, FormControl,
  Chip, Button, IconButton, InputBase, Checkbox, ListItemText, Tooltip
} from '@mui/material';
import { Menu, Search, Bell, User, Sun, Moon } from 'lucide-react';
import { useWorkflowStore } from '../store/workflowStore.js';
import { ViLogo } from './ViLogo.jsx';
import { CIRCLE_OPTIONS } from '../constants/circleConstants.js';
import { tokens } from '../theme.js';

export const Navbar = () => {
  const {
    activeRole, setActiveRole,
    currentView, setView,
    toggleSidebar,
    selectedCircleIds, setSelectedCircleIds,
    themeMode, setThemeMode
  } = useWorkflowStore();

  const isDark = themeMode === 'dark';

  const handleCircleChange = (event) => {
    const { target: { value } } = event;
    setSelectedCircleIds(typeof value === 'string' ? value.split(',') : value);
  };

  const navItems = [
    { label: 'Dashboard', view: 'dashboard' },
    { label: 'Workflows', view: 'manageWorkflows' },
    { label: 'Journey Explorer', view: 'journeyExplorer' },
    { label: 'Journey Studio', view: 'journeyStudio' },
  ];

  return (
    <AppBar
      position="sticky"
      elevation={0}
      className="atlas-navbar"
      sx={{
        bgcolor: 'background.paper',
        color: 'text.primary',
        borderBottom: '1px solid',
        borderColor: 'divider',
        height: tokens.layout.headerHeight,
        zIndex: (t) => t.zIndex.drawer + 1,
      }}
    >
      <Toolbar
        className="atlas-navbar-toolbar"
        sx={{
          minHeight: `${tokens.layout.headerHeight}px !important`,
          height: tokens.layout.headerHeight,
          px: '16px !important',
          display: 'flex',
          justifyContent: 'space-between',
          gap: 3,
        }}
      >
        {/* Left: Menu + Unchanged ViLogo + Brand + Primary Nav */}
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 3, minWidth: 0 }}>
          <IconButton
            className="atlas-navbar-menu-toggle"
            edge="start"
            aria-label="Toggle navigation"
            onClick={toggleSidebar}
            size="small"
            sx={{ color: 'text.secondary', borderRadius: '6px' }}
          >
            <Menu size={18} />
          </IconButton>

          <Box
            className="atlas-navbar-brand"
            onClick={() => setView('dashboard')}
            sx={{ display: 'flex', alignItems: 'center', gap: 2.5, cursor: 'pointer', flexShrink: 0 }}
          >
            {/* Existing Postpaid/Vi logo preserved completely unchanged */}
            <ViLogo size={32} className="atlas-navbar-logo-icon" />

            <Box sx={{ display: 'flex', flexDirection: 'column' }}>
              <Typography sx={{ fontWeight: 700, fontSize: '14px', color: 'text.primary', lineHeight: 1.15 }}>
                Postpaid
              </Typography>
              <Typography sx={{ fontWeight: 500, fontSize: '11px', color: 'text.secondary', lineHeight: 1.15 }}>
                Workflow Engine
              </Typography>
            </Box>

            <Chip
              label="PROD"
              size="small"
              sx={{
                ml: 1,
                bgcolor: tokens.colors.status.successBg,
                color: tokens.colors.status.success,
                border: '1px solid rgba(5, 150, 105, 0.25)',
                fontWeight: 700,
                fontSize: '10px',
                height: 20,
                borderRadius: '4px',
              }}
            />
          </Box>

          <Box
            sx={{
              display: { xs: 'none', lg: 'flex' },
              alignItems: 'center',
              ml: 4,
              pl: 4,
              borderLeft: '1px solid',
              borderColor: 'divider',
              gap: 1,
            }}
          >
            {navItems.map((item) => {
              const active = currentView === item.view;
              return (
                <Button
                  key={item.view}
                  onClick={() => setView(item.view)}
                  sx={{
                    height: tokens.layout.headerHeight,
                    px: 3,
                    borderRadius: 0,
                    fontSize: '13px',
                    fontWeight: active ? 600 : 500,
                    color: active ? 'primary.main' : 'text.secondary',
                    borderBottom: active ? '2px solid' : '2px solid transparent',
                    borderColor: active ? 'primary.main' : 'transparent',
                    '&:hover': { bgcolor: 'action.hover', color: 'text.primary' },
                  }}
                >
                  {item.label}
                </Button>
              );
            })}
          </Box>
        </Box>

        {/* Right: Search, Circle Selector, Role Selector, Theme Toggle, Utilities */}
        <Box sx={{ display: 'flex', alignItems: 'center', gap: 2 }}>
          <Box
            sx={{
              display: { xs: 'none', md: 'flex' },
              alignItems: 'center',
              bgcolor: isDark ? 'rgba(255,255,255,0.04)' : '#F1F5F9',
              border: '1px solid',
              borderColor: 'divider',
              borderRadius: '6px',
              px: 2.5,
              height: 32,
              width: 200,
              '&:focus-within': {
                borderColor: 'primary.main',
                bgcolor: 'background.paper',
              },
            }}
          >
            <Search size={14} style={{ opacity: 0.6 }} />
            <InputBase
              placeholder="Quick search..."
              onKeyDown={(e) => {
                if (e.key === 'Enter' && e.target.value.trim()) {
                  setView('journeyExplorer');
                }
              }}
              sx={{ ml: 2, flex: 1, fontSize: '12px', color: 'text.primary' }}
            />
          </Box>

          <FormControl size="small" sx={{ minWidth: 136 }}>
            <Select
              id="circle-select"
              multiple
              value={selectedCircleIds}
              onChange={handleCircleChange}
              displayEmpty
              renderValue={(selected) => {
                if (!selected || selected.length === 0) {
                  return <Typography sx={{ fontSize: '12px', fontWeight: 600 }}>All Circles</Typography>;
                }
                return (
                  <Box sx={{ display: 'flex', flexWrap: 'wrap', gap: 0.5 }}>
                    {selected.slice(0, 2).map((val) => {
                      const opt = CIRCLE_OPTIONS.find((c) => c.id === Number(val));
                      return (
                        <Chip
                          key={val}
                          label={opt ? opt.badge : val}
                          size="small"
                          sx={{ height: 18, fontSize: '10px', fontWeight: 700, bgcolor: opt?.color || '#334155', color: '#fff' }}
                        />
                      );
                    })}
                    {selected.length > 2 && <Chip label={`+${selected.length - 2}`} size="small" sx={{ height: 18, fontSize: '10px' }} />}
                  </Box>
                );
              }}
              sx={{ height: 32, fontSize: '12px' }}
            >
              {CIRCLE_OPTIONS.map((opt) => (
                <MenuItem key={opt.id} value={opt.id} sx={{ fontSize: '12px', py: 1 }}>
                  <Checkbox checked={selectedCircleIds.indexOf(opt.id) > -1} size="small" sx={{ p: 0.5, mr: 1 }} />
                  <Chip size="small" label={opt.badge} sx={{ bgcolor: opt.color, color: '#fff', fontSize: '9px', fontWeight: 700, height: 18, mr: 1.5 }} />
                  <ListItemText primary={opt.label} primaryTypographyProps={{ fontSize: '12px', fontWeight: 500 }} />
                </MenuItem>
              ))}
            </Select>
          </FormControl>

          <FormControl size="small" sx={{ minWidth: 118 }}>
            <Select
              id="role-select"
              value={activeRole}
              onChange={(e) => setActiveRole(e.target.value)}
              sx={{ height: 32, fontSize: '12px', fontWeight: 600 }}
            >
              <MenuItem value="Admin" sx={{ fontSize: '12px' }}>Admin</MenuItem>
              <MenuItem value="Author" sx={{ fontSize: '12px' }}>Author</MenuItem>
              <MenuItem value="Reviewer" sx={{ fontSize: '12px' }}>Reviewer</MenuItem>
              <MenuItem value="Publisher" sx={{ fontSize: '12px' }}>Publisher</MenuItem>
            </Select>
          </FormControl>

          <Tooltip title={isDark ? 'Switch to Light Mode' : 'Switch to Dark Mode'}>
            <IconButton
              size="small"
              onClick={() => setThemeMode(isDark ? 'brand-light' : 'dark')}
              sx={{ color: 'text.secondary', border: '1px solid', borderColor: 'divider', borderRadius: '6px', width: 32, height: 32 }}
            >
              {isDark ? <Sun size={15} /> : <Moon size={15} />}
            </IconButton>
          </Tooltip>

          <IconButton size="small" sx={{ color: 'text.secondary', borderRadius: '6px', width: 32, height: 32 }}>
            <Bell size={16} />
          </IconButton>
          <IconButton size="small" sx={{ color: 'text.secondary', borderRadius: '6px', width: 32, height: 32 }}>
            <User size={16} />
          </IconButton>
        </Box>
      </Toolbar>
    </AppBar>
  );
};
