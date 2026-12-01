import React, { useEffect, useState } from 'react';
import { ThemeProvider, CssBaseline, Box, Alert, Snackbar, Typography, Button } from '@mui/material';
import { getTheme } from './theme.js';
import { Navbar } from './components/Navbar';
import { Dashboard } from './components/Dashboard';
import { ManageWorkflowsPage } from './components/ManageWorkflowsPage';
import { VersionDrawer } from './components/VersionDrawer';
import { CreateWorkflowDialog } from './components/CreateWorkflowDialog';
import { DesignerCanvas } from './components/designer/DesignerCanvas';
import { ExecutionPanel } from './components/ExecutionPanel';
import { ExecutionReplayPage } from './components/designer/ExecutionReplayPage';
import { useWorkflowStore } from './store/workflowStore.js';
import { ContextSchemaPage } from './components/ContextSchemaPage';
import { BucketRegistryPage } from './components/BucketRegistryPage';
import { RuleRegistryPage } from './components/RuleRegistryPage';
import { RuleHelpPage } from './components/RuleHelpPage';
import { BucketHelpPage } from './components/BucketHelpPage';
import { BucketWorkloadPage } from './components/BucketWorkloadPage';
import { IntegrationRegistryPage } from './components/IntegrationRegistryPage';
import { WorkflowInstancesPage } from './components/WorkflowInstancesPage';
import { CustomerFormsPage } from './components/CustomerFormsPage';
import { ExecutionHistory } from './components/ExecutionHistory';
import { EventRegistryPage } from './components/EventRegistryPage';
import { JourneyExplorerPage } from './components/journey/JourneyExplorerPage';
import { JourneyStudioPage } from './components/journey/JourneyStudioPage';
import { ConfirmModal } from './components/ConfirmModal';
// Icon imports for left collapsible navigation drawer
import { tokens } from './theme.js';
import { FileText, Inbox, Sliders, Plug, Activity, FileSpreadsheet, LayoutDashboard, History, Bell, Compass, Wrench, Workflow } from 'lucide-react';
const App = () => {
    const { setWorkflows, selectedWorkflow, setSelectedWorkflow, currentView, sidebarOpen, themeMode, setView, confirmModalState, showConfirm, showAlert } = useWorkflowStore();
    const [createDialogOpen, setCreateDialogOpen] = useState(false);
    const [copyDialogOpen, setCopyDialogOpen] = useState(false);
    const [copyWorkflowSource, setCopyWorkflowSource] = useState(null);
    const [versionDrawerOpen, setVersionDrawerOpen] = useState(false);
    const [snackbar, setSnackbar] = useState({
        open: false,
        message: '',
        severity: 'success'
    });
    const showSnackbar = (message, severity = 'success') => {
        setSnackbar({ open: true, message, severity });
    };
    const fetchWorkflows = async () => {
        try {
            const response = await fetch('/api/workflows');
            if (!response.ok) {
                throw new Error('Failed to fetch workflows from server');
            }
            const data = await response.json();
            setWorkflows(data);
            if (selectedWorkflow) {
                const updated = data.find(w => w.id === selectedWorkflow.id);
                if (updated) {
                    setSelectedWorkflow(updated);
                }
                else {
                    setSelectedWorkflow(null);
                    setVersionDrawerOpen(false);
                }
            }
        }
        catch (error) {
            console.error(error);
            showSnackbar(error.message || 'Error connecting to backend API', 'error');
        }
    };
    useEffect(() => {
        fetchWorkflows();
    }, []);
    const handleCreateWorkflow = async (data) => {
        try {
            const response = await fetch('/api/workflows', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(data),
            });
            if (!response.ok) {
                const errorData = await response.json();
                throw new Error(errorData.error || 'Failed to create workflow');
            }
            showSnackbar('Workflow created successfully with initial draft (v1)!');
            setCreateDialogOpen(false);
            fetchWorkflows();
        }
        catch (error) {
            showSnackbar(error.message, 'error');
        }
    };
    const handleCopyWorkflow = async (data) => {
        if (!copyWorkflowSource)
            return;
        try {
            const response = await fetch('/api/workflows', {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(data),
            });
            if (!response.ok) {
                const errorData = await response.json();
                throw new Error(errorData.error || 'Failed to create copy workflow');
            }
            let newWf = await response.json();
            if (!newWf.versions || newWf.versions.length === 0) {
                const fetchRes = await fetch(`/api/workflows/${newWf.id}`);
                if (fetchRes.ok) {
                    newWf = await fetchRes.json();
                }
            }
            let sourceVer = null;
            if (copyWorkflowSource.versions && copyWorkflowSource.versions.length > 0) {
                if (copyWorkflowSource.activeVersion) {
                    sourceVer = copyWorkflowSource.versions.find(v => v.version === copyWorkflowSource.activeVersion);
                }
                if (!sourceVer) {
                    sourceVer = [...copyWorkflowSource.versions].sort((a, b) => b.version - a.version)[0];
                }
            }
            if (sourceVer && sourceVer.definition && sourceVer.definition.nodes && sourceVer.definition.nodes.length > 0) {
                const newDraftVersion = newWf.versions?.find(v => v.version === 1);
                if (newDraftVersion) {
                    const updateRes = await fetch(`/api/workflows/versions/${newDraftVersion.id}`, {
                        method: 'PUT',
                        headers: { 'Content-Type': 'application/json' },
                        body: JSON.stringify(sourceVer.definition),
                    });
                    if (!updateRes.ok) {
                        const errData = await updateRes.json();
                        throw new Error(errData.error || 'Failed to update copy workflow version draft');
                    }
                }
            }
            showSnackbar('Workflow copied successfully!');
            setCopyDialogOpen(false);
            setCopyWorkflowSource(null);
            fetchWorkflows();
        }
        catch (error) {
            showSnackbar(error.message, 'error');
        }
    };
    const handleDeleteWorkflow = async (id) => {
        const isConfirmed = await showConfirm({
            title: 'Delete Workflow Definition',
            message: 'Are you sure you want to delete this workflow and all its versions? This action cannot be undone.',
            confirmText: 'Delete Workflow',
            cancelText: 'Cancel',
            severity: 'error'
        });
        if (!isConfirmed)
            return;
        try {
            const response = await fetch(`/api/workflows/${id}`, {
                method: 'DELETE',
            });
            if (!response.ok) {
                const errorData = await response.json();
                throw new Error(errorData.error || 'Failed to delete workflow');
            }
            showSnackbar('Workflow definition deleted.');
            fetchWorkflows();
        }
        catch (error) {
            showSnackbar(error.message, 'error');
        }
    };
    const handleCreateDraftVersion = async () => {
        if (!selectedWorkflow)
            return;
        try {
            let initialGraph = null;
            if (selectedWorkflow.versions && selectedWorkflow.versions.length > 0) {
                const sorted = [...selectedWorkflow.versions].sort((a, b) => b.version - a.version);
                const latestVersion = sorted[0];
                if (latestVersion && latestVersion.definition) {
                    initialGraph = JSON.parse(JSON.stringify(latestVersion.definition));
                }
            }
            const targetGraph = initialGraph || {
                nodes: [
                    { id: 'start-1', type: 'START', label: 'Start', position: { x: 250, y: 50 }, data: {} },
                    { id: 'end-1', type: 'END', label: 'End', position: { x: 250, y: 400 }, data: {} }
                ],
                edges: [
                    { id: 'e-1', source: 'start-1', target: 'end-1' }
                ],
                metadata: {}
            };
            const response = await fetch(`/api/workflows/${selectedWorkflow.id}/versions`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify(targetGraph),
            });
            if (!response.ok) {
                const errorData = await response.json();
                throw new Error(errorData.error || 'Failed to create version draft');
            }
            showSnackbar('New version draft created.');
            fetchWorkflows();
        }
        catch (error) {
            showSnackbar(error.message, 'error');
        }
    };
    const handleTransitionStatus = async (versionId, status) => {
        try {
            const response = await fetch(`/api/workflows/versions/${versionId}/status`, {
                method: 'PUT',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ status }),
            });
            if (!response.ok) {
                const errorData = await response.json();
                throw new Error(errorData.error || 'Failed to transition version status');
            }
            showSnackbar(`Version status transitioned to ${status}.`);
            fetchWorkflows();
        }
        catch (error) {
            showSnackbar(error.message, 'error');
        }
    };
    const handleDeleteVersion = async (versionId) => {
        const isConfirmed = await showConfirm({
            title: 'Delete Workflow Version',
            message: 'Are you sure you want to delete this version draft? This action cannot be undone.',
            confirmText: 'Delete Version',
            cancelText: 'Cancel',
            severity: 'error'
        });
        if (!isConfirmed)
            return;
        try {
            const response = await fetch(`/api/workflows/versions/${versionId}`, {
                method: 'DELETE',
            });
            if (!response.ok) {
                const errorData = await response.json();
                throw new Error(errorData.error || 'Failed to delete version');
            }
            showSnackbar('Workflow version deleted.');
            fetchWorkflows();
        }
        catch (error) {
            showSnackbar(error.message, 'error');
        }
    };
    const handleOpenVersions = (workflow) => {
        setSelectedWorkflow(workflow);
        setVersionDrawerOpen(true);
    };
    const sidebarGroups = [
        {
            title: 'Core',
            items: [
                { label: 'Dashboard', view: 'dashboard', icon: LayoutDashboard },
                { label: 'Manage Workflows', view: 'manageWorkflows', icon: Workflow },
            ],
        },
        {
            title: 'Investigation',
            items: [
                { label: 'Journey Explorer', view: 'journeyExplorer', icon: Compass },
                { label: 'Journey Studio', view: 'journeyStudio', icon: Wrench },
            ],
        },
        {
            title: 'Registries',
            items: [
                { label: 'Context Schemas', view: 'contextSchema', icon: FileText },
                { label: 'Bucket Registry', view: 'buckets', icon: Inbox },
                { label: 'Rule Registry', view: 'rules', icon: Sliders },
                { label: 'Event Registry', view: 'events', icon: Bell },
                { label: 'Integrations', view: 'integrations', icon: Plug },
            ],
        },
        {
            title: 'Operations',
            items: [
                { label: 'Instances', view: 'instances', icon: Activity },
                { label: 'Bucket Workload', view: 'bucketWorkload', icon: LayoutDashboard },
                { label: 'Customer Forms', view: 'customerForms', icon: FileSpreadsheet },
                { label: 'Execution History', view: 'executions', icon: History },
            ],
        },
    ];
    return (<ThemeProvider theme={getTheme(themeMode)}>
      <CssBaseline />
      <Box sx={{ display: 'flex', flexDirection: 'column', height: '100vh', bgcolor: 'background.default', transition: 'background-color 0.2s ease' }}>
        {currentView === 'designer' ? (<DesignerCanvas onRefreshWorkflows={fetchWorkflows} onShowNotification={showSnackbar}/>) : currentView === 'executor' ? (<ExecutionPanel onShowNotification={showSnackbar}/>) : currentView === 'replay' ? (<ExecutionReplayPage onShowNotification={showSnackbar}/>) : (<>
            <Navbar />
            <Box sx={{ display: 'flex', flexGrow: 1, overflow: 'hidden', height: `calc(100vh - ${tokens.layout.headerHeight}px)` }}>
              <Box sx={{
                width: sidebarOpen ? tokens.layout.sidebarExpanded : tokens.layout.sidebarCollapsed,
                flexShrink: 0,
                bgcolor: tokens.colors.nav.bg,
                borderRight: `1px solid ${tokens.colors.nav.border}`,
                transition: 'width 0.15s ease-in-out',
                display: 'flex',
                flexDirection: 'column',
                gap: 3,
                py: 4,
                px: sidebarOpen ? 2.5 : 1.5,
                overflowX: 'hidden',
                overflowY: 'auto',
                whiteSpace: 'nowrap',
                height: '100%'
            }}>
                {sidebarGroups.map((group) => (
                  <Box key={group.title} sx={{ display: 'flex', flexDirection: 'column', gap: 0.5 }}>
                    {sidebarOpen && (
                      <Typography sx={{
                        px: 2.5,
                        py: 1,
                        fontSize: '10px',
                        fontWeight: 700,
                        letterSpacing: '0.08em',
                        textTransform: 'uppercase',
                        color: tokens.colors.nav.sectionLabel,
                      }}>
                        {group.title}
                      </Typography>
                    )}
                    {group.items.map((item) => {
                      const isActive = currentView === item.view;
                      const IconComponent = item.icon;
                      return (
                        <Button
                          key={item.view}
                          onClick={() => setView(item.view)}
                          title={!sidebarOpen ? item.label : undefined}
                          sx={{
                            justifyContent: sidebarOpen ? 'flex-start' : 'center',
                            px: sidebarOpen ? 2.5 : 0,
                            py: 1.5,
                            minWidth: 0,
                            height: 36,
                            borderRadius: '6px',
                            borderLeft: isActive ? `2px solid ${tokens.colors.brand.crimson.main}` : '2px solid transparent',
                            bgcolor: isActive ? tokens.colors.nav.bgActive : 'transparent',
                            color: isActive ? tokens.colors.nav.textActive : tokens.colors.nav.text,
                            '&:hover': {
                              bgcolor: isActive ? tokens.colors.nav.bgActive : tokens.colors.nav.bgHover,
                              color: '#FFFFFF',
                            },
                          }}
                        >
                          <Box sx={{ display: 'flex', alignItems: 'center', justifyContent: 'center', color: isActive ? tokens.colors.brand.crimson.main : 'inherit' }}>
                            <IconComponent size={17} />
                          </Box>
                          {sidebarOpen && (
                            <Typography sx={{ ml: 2.5, fontWeight: isActive ? 600 : 500, fontSize: '13px', color: 'inherit' }}>
                              {item.label}
                            </Typography>
                          )}
                        </Button>
                      );
                    })}
                  </Box>
                ))}
              </Box>

              <Box sx={{ flexGrow: 1, overflowY: 'auto', height: '100%', width: '100%' }}>
                {currentView === 'manageWorkflows' ? (<ManageWorkflowsPage onOpenCreate={() => setCreateDialogOpen(true)} onOpenVersions={handleOpenVersions} onDeleteWorkflow={handleDeleteWorkflow} onShowNotification={showSnackbar} onOpenCopy={(wf) => {
                    setCopyWorkflowSource(wf);
                    setCopyDialogOpen(true);
                }}/>) : currentView === 'contextSchema' ? (<ContextSchemaPage onShowNotification={showSnackbar}/>) : currentView === 'buckets' ? (<BucketRegistryPage onShowNotification={showSnackbar}/>) : currentView === 'rules' ? (<RuleRegistryPage onShowNotification={showSnackbar}/>) : currentView === 'ruleHelp' ? (<RuleHelpPage onShowNotification={showSnackbar}/>) : currentView === 'bucketHelp' ? (<BucketHelpPage onShowNotification={showSnackbar}/>) : currentView === 'events' ? (<EventRegistryPage onShowNotification={showSnackbar}/>) : currentView === 'integrations' ? (<IntegrationRegistryPage onShowNotification={showSnackbar}/>) : currentView === 'bucketWorkload' ? (<BucketWorkloadPage onShowNotification={showSnackbar}/>) : currentView === 'instances' ? (<WorkflowInstancesPage onShowNotification={showSnackbar}/>) : currentView === 'customerForms' ? (<CustomerFormsPage onShowNotification={showSnackbar}/>) : currentView === 'executions' ? (<ExecutionHistory onShowNotification={showSnackbar}/>) : currentView === 'journeyExplorer' ? (<JourneyExplorerPage onShowNotification={showSnackbar}/>) : currentView === 'journeyStudio' ? (<JourneyStudioPage onShowNotification={showSnackbar}/>) : (<Dashboard />)}
              </Box>
            </Box>
          </>)}

        <VersionDrawer open={versionDrawerOpen} onClose={() => setVersionDrawerOpen(false)} onCreateDraft={handleCreateDraftVersion} onTransitionStatus={handleTransitionStatus} onDeleteVersion={handleDeleteVersion}/>

        <CreateWorkflowDialog open={createDialogOpen} onClose={() => setCreateDialogOpen(false)} onSubmit={handleCreateWorkflow}/>

        <CreateWorkflowDialog open={copyDialogOpen} onClose={() => {
            setCopyDialogOpen(false);
            setCopyWorkflowSource(null);
        }} onSubmit={handleCopyWorkflow} initialData={copyWorkflowSource ? {
            name: `${copyWorkflowSource.name} Copy`,
            key: `${copyWorkflowSource.key}_COPY`,
            description: copyWorkflowSource.description || '',
            circleId: copyWorkflowSource.circleId
        } : null} mode="copy"/>

        <Snackbar open={snackbar.open} autoHideDuration={6000} onClose={() => setSnackbar({ ...snackbar, open: false })} anchorOrigin={{ vertical: 'bottom', horizontal: 'right' }}>
          <Alert onClose={() => setSnackbar({ ...snackbar, open: false })} severity={snackbar.severity} sx={{ width: '100%', borderRadius: 2 }}>
            {snackbar.message}
          </Alert>
        </Snackbar>

        <ConfirmModal {...confirmModalState} />
      </Box>
    </ThemeProvider>);
};
export default App;
