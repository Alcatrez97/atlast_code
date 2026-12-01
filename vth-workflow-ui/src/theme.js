import { createTheme } from '@mui/material/styles';

// Enterprise Design System Tokens (Linear / Stripe / Datadog inspired)
export const tokens = {
    colors: {
        brand: {
            crimson: {
                main: '#EE2737',
                dark: '#C91D2B',
                soft: 'rgba(238, 39, 55, 0.10)',
                80: '#F3525F',
                60: '#F57D87',
                40: '#F8A9AF',
                20: '#FCD4D7',
            },
            mustard: {
                main: '#FFC600',
                80: '#FFD133',
                60: '#FFDD66',
                40: '#FFE899',
                20: '#FFF4CC',
            },
        },
        slate: {
            950: '#0B0F19',
            900: '#111827',
            800: '#1E293B',
            700: '#334155',
            600: '#475569',
            500: '#64748B',
            400: '#94A3B8',
            300: '#CBD5E1',
            200: '#E2E8F0',
            100: '#F1F5F9',
            50: '#F8FAFC',
            // Keep legacy keys for backward compatibility with existing components
            80: '#475569',
            60: '#64748B',
            40: '#94A3B8',
            20: '#CBD5E1',
            10: '#E2E8F0',
            5: '#F8FAFC',
        },
        nav: {
            bg: '#161925',
            bgHover: 'rgba(255, 255, 255, 0.06)',
            bgActive: 'rgba(238, 39, 55, 0.14)',
            text: '#94A3B8',
            textActive: '#FFFFFF',
            sectionLabel: '#64748B',
            border: 'rgba(255, 255, 255, 0.08)',
        },
        status: {
            success: '#059669',
            successBg: 'rgba(5, 150, 105, 0.10)',
            warning: '#D97706',
            warningBg: 'rgba(217, 119, 6, 0.10)',
            error: '#DC2626',
            errorBg: 'rgba(220, 38, 38, 0.10)',
            info: '#2563EB',
            infoBg: 'rgba(37, 99, 235, 0.10)',
        },
        basic: {
            black: '#0F172A',
            white: '#FFFFFF',
        },
        accent: {
            sky: '#0EA5E9',
            terracotta: '#FF8E75',
            lime: '#69EF00',
            blue: '#2563EB',
            rose: '#F9E8D0',
            purple: '#7C3AED',
        },
    },
    typography: {
        fontFamily: '"Inter", -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif',
        monoFamily: '"JetBrains Mono", "Fira Code", ui-monospace, SFMono-Regular, Menlo, monospace',
    },
    shape: {
        borderRadius: 8,
    },
    layout: {
        headerHeight: 56,
        sidebarExpanded: 240,
        sidebarCollapsed: 60,
        drawerWidth: 480,
    },
};

export const getTheme = (mode = 'brand-light') => {
    const isDark = mode === 'dark';

    const bgDefault = isDark ? '#0B0F19' : '#F8FAFC';
    const bgPaper = isDark ? '#111827' : '#FFFFFF';
    const bgSubtle = isDark ? '#1E293B' : '#F1F5F9';
    const textPrimary = isDark ? '#F1F5F9' : '#0F172A';
    const textSecondary = isDark ? '#94A3B8' : '#475569';
    const borderColor = isDark ? '#1E293B' : '#E2E8F0';
    const borderStrong = isDark ? '#334155' : '#CBD5E1';

    return createTheme({
        spacing: 8, // Standard 8px spacing scale (0.5=4px, 1=8px, 1.5=12px, 2=16px, 3=24px, 4=32px)
        shape: {
            borderRadius: tokens.shape.borderRadius,
        },
        palette: {
            mode: isDark ? 'dark' : 'light',
            primary: {
                main: tokens.colors.brand.crimson.main,
                light: tokens.colors.brand.crimson[80],
                dark: tokens.colors.brand.crimson.dark,
                contrastText: '#FFFFFF',
            },
            secondary: {
                main: isDark ? '#CBD5E1' : '#1E293B',
                light: '#475569',
                contrastText: isDark ? '#0F172A' : '#FFFFFF',
            },
            error: { main: tokens.colors.status.error },
            warning: { main: tokens.colors.status.warning },
            info: { main: tokens.colors.status.info },
            success: { main: tokens.colors.status.success },
            background: {
                default: bgDefault,
                paper: bgPaper,
            },
            text: {
                primary: textPrimary,
                secondary: textSecondary,
            },
            divider: borderColor,
            action: {
                hover: isDark ? 'rgba(255, 255, 255, 0.04)' : 'rgba(15, 23, 42, 0.03)',
            },
        },
        typography: {
            fontFamily: tokens.typography.fontFamily,
            h1: { fontSize: '24px', fontWeight: 600, color: textPrimary, letterSpacing: '-0.02em', lineHeight: 1.25 },
            h2: { fontSize: '22px', fontWeight: 600, color: textPrimary, letterSpacing: '-0.015em', lineHeight: 1.3 },
            h3: { fontSize: '18px', fontWeight: 600, color: textPrimary, letterSpacing: '-0.01em', lineHeight: 1.35 },
            h4: { fontSize: '16px', fontWeight: 600, color: textPrimary, lineHeight: 1.4 },
            h5: { fontSize: '15px', fontWeight: 600, color: textPrimary, lineHeight: 1.4 },
            h6: { fontSize: '14px', fontWeight: 600, color: textPrimary, lineHeight: 1.4 },
            body1: { fontSize: '14px', color: textPrimary, lineHeight: 1.5 },
            body2: { fontSize: '13px', color: textSecondary, lineHeight: 1.5 },
            caption: { fontSize: '12px', color: textSecondary, lineHeight: 1.4 },
            button: { textTransform: 'none', fontWeight: 500, fontSize: '13px' },
        },
        components: {
            MuiCssBaseline: {
                styleOverrides: `
                  body {
                    background-color: ${bgDefault};
                    color: ${textPrimary};
                    -webkit-font-smoothing: antialiased;
                    -moz-osx-font-smoothing: grayscale;
                  }
                  ::-webkit-scrollbar { width: 6px; height: 6px; }
                  ::-webkit-scrollbar-track { background: transparent; }
                  ::-webkit-scrollbar-thumb { background: ${borderStrong}; border-radius: 3px; }
                `,
            },
            MuiButton: {
                defaultProps: {
                    disableElevation: true,
                },
                styleOverrides: {
                    root: {
                        textTransform: 'none',
                        borderRadius: '6px',
                        padding: '6px 14px',
                        minHeight: '34px',
                        fontWeight: 600,
                        fontSize: '13px',
                        boxShadow: 'none',
                        transition: 'background-color 120ms ease, border-color 120ms ease, color 120ms ease',
                    },
                    sizeSmall: {
                        minHeight: '28px',
                        padding: '4px 10px',
                        fontSize: '12px',
                    },
                    outlined: {
                        borderColor: borderStrong,
                    },
                },
            },
            MuiCard: {
                defaultProps: {
                    elevation: 0,
                },
                styleOverrides: {
                    root: {
                        borderRadius: '8px',
                        boxShadow: 'none',
                        border: `1px solid ${borderColor}`,
                        backgroundImage: 'none',
                        backgroundColor: bgPaper,
                        padding: 0, // Never double-pad Card + CardContent
                        transition: 'border-color 140ms ease',
                    },
                },
            },
            MuiPaper: {
                defaultProps: {
                    elevation: 0,
                },
                styleOverrides: {
                    root: {
                        backgroundImage: 'none',
                    },
                    outlined: {
                        borderColor: borderColor,
                    },
                },
            },
            MuiOutlinedInput: {
                styleOverrides: {
                    root: {
                        borderRadius: '6px',
                        fontSize: '13px',
                        '& .MuiOutlinedInput-notchedOutline': {
                            borderColor: borderStrong,
                        },
                        '&:hover .MuiOutlinedInput-notchedOutline': {
                            borderColor: textSecondary,
                        },
                    },
                    inputSizeSmall: {
                        padding: '7px 12px',
                        fontSize: '13px',
                    },
                },
            },
            MuiInputLabel: {
                styleOverrides: {
                    root: {
                        fontSize: '13px',
                    },
                },
            },
            MuiTab: {
                styleOverrides: {
                    root: {
                        textTransform: 'none',
                        fontWeight: 600,
                        fontSize: '13px',
                        minHeight: '42px',
                    },
                },
            },
            MuiTableCell: {
                styleOverrides: {
                    root: {
                        borderBottom: `1px solid ${borderColor}`,
                        padding: '10px 14px',
                        fontSize: '13px',
                        color: textPrimary,
                    },
                    head: {
                        fontWeight: 600,
                        color: textSecondary,
                        backgroundColor: bgSubtle,
                        textTransform: 'uppercase',
                        fontSize: '11px',
                        letterSpacing: '0.05em',
                        padding: '9px 14px',
                    },
                },
            },
            MuiTableRow: {
                styleOverrides: {
                    root: {
                        transition: 'background-color 120ms ease',
                        '&:hover': {
                            backgroundColor: isDark ? 'rgba(255,255,255,0.03)' : '#F8FAFC',
                        },
                    },
                },
            },
            MuiChip: {
                styleOverrides: {
                    root: {
                        borderRadius: '4px',
                        fontWeight: 500,
                        fontSize: '11px',
                        height: '22px',
                    },
                    sizeSmall: {
                        height: '20px',
                        fontSize: '11px',
                    },
                },
            },
            MuiDialog: {
                styleOverrides: {
                    paper: {
                        borderRadius: '10px',
                        border: `1px solid ${borderColor}`,
                    },
                },
            },
        },
    });
};
