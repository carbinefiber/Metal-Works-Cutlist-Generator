/**
 * HVAC Cutlist Generator
 * Development Version - Browser-based
 */

// ===== APP STATE =====
const AppState = {
    currentScreen: 'input',
    currentDuct: {
        typeId: 'rectangular',
        dimensions: { H: 0, W: 0, L: 0 },
        quantity: 1,
        labelMode: 'auto',
        label: '',
        sideA: 'none',
        flangeSizeA: 1,
        sideB: 'none',
        flangeSizeB: 1,
        wallThickness: 0.05, // 16 ga galvanized sheet metal (0.05")
        notes: ''
    },
    cutlist: [],
    // Current project metadata
    currentProject: {
        id: '',
        title: '',
        material: 'Galvanized Steel',
        gauge: 0.05, // 16 ga = 0.05"
        jobNumber: '',
        createdAt: '',
        updatedAt: ''
    },
    threeScene: null,
    threeCamera: null,
    threeRenderer: null,
    threeMesh: null,
    threeControls: null,
    ductTypes: [
        { id: 'rectangular', name: 'Straight Duct', params: ['H', 'W', 'L'], labels: ['Height (H)', 'Width (W)', 'Length (L)'] }
    ]
};

// ===== DOM REFERENCES =====
const DOM = {
    app: document.getElementById('root')
};

// ===== FRACTION UTILITY =====
const FractionUtil = {
    // Parse "1-1/2" or "1.5" or "1/2" into decimal inches
    parseFraction(str) {
        if (!str || str.trim() === '') return 0;
        str = str.trim();
        
        // Already a clean decimal (no spaces or fractions)
        if (/^-?\d+(\.\d+)?$/.test(str)) {
            return parseFloat(str);
        }
        
        // Whole number followed by fraction: "1-1/2" or "1 1/2"
        const mixedMatch = str.match(/^(\d+)\s*[-\s]\s*(\d+)\s*\/\s*(\d+)$/);
        if (mixedMatch) {
            const whole = parseInt(mixedMatch[1]);
            const num = parseInt(mixedMatch[2]);
            const den = parseInt(mixedMatch[3]);
            if (den === 0) return 0;
            return whole + num / den;
        }
        
        // Just a fraction: "3/4"
        const fracMatch = str.match(/^\s*(\d+)\s*\/\s*(\d+)\s*$/);
        if (fracMatch) {
            const num = parseInt(fracMatch[1]);
            const den = parseInt(fracMatch[2]);
            if (den === 0) return 0;
            return num / den;
        }
        
        // Fallback
        return parseFloat(str) || 0;
    },
    
    // Convert decimal inches to "1-1/2" format (16ths)
    formatFraction(decimal, maxDenom = 16) {
        if (decimal === 0) return '0';
        
        const whole = Math.floor(decimal);
        const frac = decimal - whole;
        
        if (frac === 0) {
            return whole.toString();
        }
        
        // Find the closest fraction with denominator up to maxDenom
        let bestNum = 0, bestDen = 1, bestDiff = frac;
        for (let d = 2; d <= maxDenom; d++) {
            const n = Math.round(frac * d);
            const diff = Math.abs(frac - n / d);
            if (diff < bestDiff) {
                bestNum = n;
                bestDen = d;
                bestDiff = diff;
            }
        }
        
        // Use the closest common denominations preferred
        const preferred = [2, 4, 8, 16, 32, 64];
        let best = { n: bestNum, d: bestDen };
        for (const d of preferred) {
            if (d > maxDenom) break;
            const n = Math.round(frac * d);
            const diff = Math.abs(frac - n / d);
            if (diff < Math.abs(frac - best.n / best.d)) {
                best = { n, d };
            }
        }
        
        if (best.n === 0) {
            return whole.toString();
        }
        
        if (whole === 0) {
            return `${best.n}/${best.d}`;
        }
        return `${whole}-${best.n}/${best.d}`;
    },
    
    // Check if a number can be cleanly expressed in 16ths
    isFractional(decimal) {
        const frac = decimal % 1;
        const rounded = Math.round(frac * 16) / 16;
        return Math.abs(frac - rounded) < 0.001 && frac > 0;
    }
};

// ===== UTILITY FUNCTIONS =====
const Utils = {
    generateId() {
        return 'd' + Math.random().toString(36).substr(2, 9) + Date.now().toString(36);
    },
    
    parseDimension(str) {
        return FractionUtil.parseFraction(str);
    },
    
    formatDimension(decimal, useFraction) {
        return useFraction ? FractionUtil.formatFraction(decimal) : decimal.toString();
    },
    
    formatDimensions(dimensions, typeId, useFraction) {
        const fmt = (val) => useFraction ? FractionUtil.formatFraction(val) : val.toString();
        switch (typeId) {
            case 'rectangular':
                return `${fmt(dimensions.H)}"/${fmt(dimensions.W)}"-${fmt(dimensions.L)}"`;
            default:
                return `${fmt(dimensions.H)}"/${fmt(dimensions.W)}"-${fmt(dimensions.L)}"`;
        }
    },
    
    validateDuct(typeId, dimensions) {
        return dimensions.H >= 4 && dimensions.H <= 72 &&
               dimensions.W >= 4 && dimensions.W <= 72 &&
               dimensions.L >= 1 && dimensions.L <= 240 &&
               dimensions.H > 0 && dimensions.W > 0 && dimensions.L > 0;
    },

    // Check that Side A and Side B both have a valid connection (not "none")
    validateSideConnections(sideA, sideB) {
        const validConnections = ['flange', 'flange-in', 'sd', 'ds', 'raw'];
        return (sideA && validConnections.includes(sideA)) &&
               (sideB && validConnections.includes(sideB));
    },

    // Returns an array of error identifiers for display purposes
    getValidationErrors() {
        const d = AppState.currentDuct;
        const errors = [];

        // Dimension validation — all 3 must be non-zero and within range
        if (!Utils.validateDuct(d.typeId, d.dimensions)) {
            errors.push('dimensions');
        }

        // Side connection validation — both must be active (not "none")
        if (!Utils.validateSideConnections(d.sideA, d.sideB)) {
            if (!d.sideA || d.sideA === 'none') {
                errors.push('sideA');
            }
            if (!d.sideB || d.sideB === 'none') {
                errors.push('sideB');
            }
        }

        // Quantity must be a positive integer
        if (!d.quantity || d.quantity < 1) {
            errors.push('quantity');
        }

        // Label — required when using custom label mode
        if ((d.labelMode === 'custom') && !d.label || d.label === '') {
            errors.push('label');
        }

        // Notes required
        if (!d.notes || d.notes === '') {
            errors.push('notes');
        }

        return errors;
    },

    saveToLocalStorage() {
        try {
            localStorage.setItem('hvac_cutlist', JSON.stringify(AppState.cutlist));
            localStorage.setItem('hvac_cutlist_count', AppState.cutlist.length.toString());
            // Also save to current project if active
            if (AppState.currentProject.id) {
                const projectData = { ...AppState.currentProject };
                projectData.cutlist = AppState.cutlist;
                projectData.currentDuct = { ...AppState.currentDuct };
                projectData.updatedAt = new Date().toISOString();
                ProjectManager.saveProject(projectData);
            }
        } catch (e) {
            console.warn('localStorage save failed:', e);
        }
    },
    
    loadFromLocalStorage() {
        try {
            const saved = localStorage.getItem('hvac_cutlist');
            if (saved) {
                const parsed = JSON.parse(saved);
                if (Array.isArray(parsed) && parsed.length > 0) {
                    AppState.cutlist = parsed;
                }
            }
        } catch (e) {
            console.warn('localStorage load failed:', e);
            AppState.cutlist = [];
        }
    }
};

// ===== PROJECT MANAGEMENT =====
const ProjectManager = {
    STORAGE_KEY_PREFIX: 'hvac_project_',
    ACTIVE_PROJECT_KEY: 'hvac_active_project_id',

    // Get all projects from localStorage
    listProjects() {
        const projects = [];
        for (let i = 0; i < localStorage.length; i++) {
            const key = localStorage.key(i);
            if (key && key.startsWith(this.STORAGE_KEY_PREFIX)) {
                try {
                    const projectData = JSON.parse(localStorage.getItem(key));
                    if (projectData && projectData.title) {
                        projects.push({
                            id: projectData.id,
                            title: projectData.title,
                            material: projectData.material || 'Galvanized Steel',
                            gauge: projectData.gauge || 0.05,
                            jobNumber: projectData.jobNumber || '',
                            createdAt: projectData.createdAt,
                            updatedAt: projectData.updatedAt,
                            cutlistCount: (projectData.cutlist || []).length,
                            item: projectData // full data for saving
                        });
                    }
                } catch (e) {
                    console.warn('Failed to parse project:', key, e);
                }
            }
        }
        // Sort by updatedAt descending
        projects.sort((a, b) => new Date(b.updatedAt) - new Date(a.updatedAt));
        return projects;
    },

    // Get project ID from localStorage key
    _getKey(projectId) {
        return this.STORAGE_KEY_PREFIX + projectId;
    },

    // Save a project
    saveProject(projectData) {
        const key = this._getKey(projectData.id);
        projectData.updatedAt = new Date().toISOString();
        localStorage.setItem(key, JSON.stringify(projectData));
        // Set as active project
        localStorage.setItem(this.ACTIVE_PROJECT_KEY, projectData.id);
    },

    // Load a project by ID
    loadProject(projectId) {
        const key = this._getKey(projectId);
        try {
            const data = localStorage.getItem(key);
            if (!data) return null;
            return JSON.parse(data);
        } catch (e) {
            console.warn('Failed to load project:', projectId, e);
            return null;
        }
    },

    // Delete a project
    deleteProject(projectId) {
        const key = this._getKey(projectId);
        localStorage.removeItem(key);
        // If this was the active project, clear it
        const activeId = localStorage.getItem(this.ACTIVE_PROJECT_KEY);
        if (activeId === projectId) {
            localStorage.removeItem(this.ACTIVE_PROJECT_KEY);
        }
    },

    // Export project as JSON file
    exportProject(projectData) {
        const json = JSON.stringify(projectData, null, 2);
        const blob = new Blob([json], { type: 'application/json' });
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = `${projectData.title.replace(/[^a-zA-Z0-9]/g, '_')}_project.json`;
        link.style.display = 'none';
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        URL.revokeObjectURL(url);
    },

    // Import project from JSON file
    importProject(jsonText) {
        try {
            const projectData = JSON.parse(jsonText);
            // Generate new ID to avoid conflicts
            projectData.id = Utils.generateId();
            projectData.title = projectData.title || 'Imported Project';
            projectData.createdAt = new Date().toISOString();
            projectData.updatedAt = new Date().toISOString();
            this.saveProject(projectData);
            return true;
        } catch (e) {
            console.warn('Failed to import project:', e);
            return false;
        }
    },

    // Get active project ID
    getActiveProjectId() {
        return localStorage.getItem(this.ACTIVE_PROJECT_KEY);
    }
};

// ===== PROJECT UI =====
const ProjectUI = {
    currentNewProjectData: null,

    // Open the project management modal
    openManageModal() {
        const modal = document.getElementById('project-modal');
        if (!modal) return;
        modal.style.display = 'flex';
        this.refreshProjectList();
    },

    // Close the project management modal
    closeModal() {
        const modal = document.getElementById('project-modal');
        if (modal) modal.style.display = 'none';
    },

    // Close the new project modal
    closeNewProjectModal() {
        const modal = document.getElementById('new-project-modal');
        if (modal) modal.style.display = 'none';
        this.currentNewProjectData = null;
    },

    // Open the new project modal
    newProject() {
        this.closeManageModal();
        const modal = document.getElementById('new-project-modal');
        if (!modal) return;
        modal.style.display = 'flex';
        document.getElementById('new-project-title').textContent = '➕ New Project';
        document.getElementById('new-project-title-input').value = '';
        document.getElementById('new-project-job').value = '';
        document.getElementById('new-project-material').value = 'Galvanized Steel';
        document.getElementById('new-project-seam').value = 'Pittsburgh Lock';
        // Default to 16 ga (0.058")
        document.getElementById('new-project-gauge').value = '0.058';
        this.currentNewProjectData = null;
    },

    closeManageModal() {
        this.closeModal();
    },

    // Create a new project and load it
    createProject() {
        const title = document.getElementById('new-project-title-input').value.trim();
        const jobNumber = document.getElementById('new-project-job').value.trim();
        const material = document.getElementById('new-project-material').value;
        const seamType = document.getElementById('new-project-seam').value;
        const gauge = parseFloat(document.getElementById('new-project-gauge').value);

        if (!title) {
            alert('Please enter a project title.');
            return;
        }

        const projectData = {
            id: Utils.generateId(),
            title: title,
            material: material,
            seamType: seamType,
            gauge: gauge || 0.058,
            jobNumber: jobNumber,
            cutlist: [],
            currentDuct: {
                typeId: 'rectangular',
                dimensions: { H: 0, W: 0, L: 0 },
                quantity: 1,
                labelMode: 'auto',
                label: '',
                sideA: 'none',
                flangeSizeA: 1,
                sideB: 'none',
                flangeSizeB: 1,
                wallThickness: gauge || 0.05,
                notes: ''
            },
            createdAt: new Date().toISOString(),
            updatedAt: new Date().toISOString()
        };

        // Save the project
        ProjectManager.saveProject(projectData);

        // Load the project into the app
        this.loadProjectIntoApp(projectData);

        // Close the modal
        this.closeNewProjectModal();
    },

    // Load a project into the app
    loadProjectIntoApp(projectData) {
        // Restore project metadata
        AppState.currentProject = { ...projectData };

        // Restore cutlist
        AppState.cutlist = projectData.cutlist || [];

        // Restore current duct state
        if (projectData.currentDuct) {
            AppState.currentDuct = { ...projectData.currentDuct };
        }

        // Update the UI
        this.showProjectInfoBar();
        UI.updateFields();
        UI.renderCutlist();
        Utils.saveToLocalStorage();
    },

    // Save current project (merge current app state into project)
    saveCurrentProject() {
        if (!AppState.currentProject.id) {
            alert('No active project. Create a new project first.');
            return;
        }

        const projectData = { ...AppState.currentProject };
        projectData.cutlist = AppState.cutlist;
        projectData.currentDuct = { ...AppState.currentDuct };
        projectData.updatedAt = new Date().toISOString();

        ProjectManager.saveProject(projectData);

        // Show success feedback
        const btn = event.target;
        if (btn) {
            btn.classList.add('added');
            setTimeout(() => btn.classList.remove('added'), 1000);
        }
    },

    // Delete current project
    deleteCurrentProject() {
        if (!AppState.currentProject.id) {
            alert('No active project.');
            return;
        }

        if (confirm(`Are you sure you want to delete "${AppState.currentProject.title}"? This cannot be undone.`)) {
            ProjectManager.deleteProject(AppState.currentProject.id);

            // Clear current project
            AppState.currentProject = {
                id: '',
                title: '',
                material: 'Galvanized Steel',
                gauge: 0.05,
                jobNumber: '',
                createdAt: '',
                updatedAt: ''
            };

            // Reset UI
            this.hideProjectInfoBar();
            UI.updateFields();
        }
    },

    // Export current project as JSON
    exportCurrentProject() {
        if (!AppState.currentProject.id) {
            alert('No active project.');
            return;
        }

        const projectData = { ...AppState.currentProject };
        projectData.cutlist = AppState.cutlist;
        projectData.currentDuct = { ...AppState.currentDuct };
        ProjectManager.exportProject(projectData);
    },

    // Refresh the project list in the modal
    refreshProjectList() {
        const container = document.getElementById('project-list-container');
        const projects = ProjectManager.listProjects();

        if (projects.length === 0) {
            container.innerHTML = '<div style="text-align:center; padding:24px; color:#6b7280;">No projects yet. Create one to get started.</div>';
            return;
        }

        container.innerHTML = projects.map(project => `
            <div style="background:#f9fafb; border:1px solid #e5e7eb; border-radius:10px; padding:12px; margin-bottom:8px; display:flex; justify-content:space-between; align-items:center;">
                <div>
                    <div style="font-weight:600; color:#1f2937; font-size:14px;">${project.title}</div>
                    <div style="font-size:12px; color:#6b7280; margin-top:2px;">
                        ${project.jobNumber ? 'Job #' + project.jobNumber + ' • ' : ''}${project.material} • ${project.cutlistCount} items
                    </div>
                </div>
                <div style="display:flex; gap:6px;">
                    <button class="btn btn-primary" onclick="ProjectUI.loadProject('${project.id}')" style="padding:6px 12px; font-size:12px; min-height:auto;">Load</button>
                    <button class="btn btn-outline" onclick="ProjectUI.exportProjectItem('${project.id}')" style="padding:6px 12px; font-size:12px; min-height:auto;">📤</button>
                    <button class="btn btn-outline" onclick="ProjectUI.deleteProjectItem('${project.id}')" style="padding:6px 12px; font-size:12px; min-height:auto; color:#ef4444;">🗑️</button>
                </div>
            </div>
        `).join('');
    },

    // Load a project from the list
    loadProject(projectId) {
        const projectData = ProjectManager.loadProject(projectId);
        if (!projectData) {
            alert('Failed to load project.');
            return;
        }

        if (AppState.cutlist.length > 0 && !confirm('This will replace your current cutlist. Continue?')) {
            return;
        }

        this.loadProjectIntoApp(projectData);
        this.closeModal();
    },

    // Export a specific project from the list
    exportProjectItem(projectId) {
        const projectData = ProjectManager.loadProject(projectId);
        if (!projectData) {
            alert('Failed to load project for export.');
            return;
        }
        ProjectManager.exportProject(projectData);
    },

    // Delete a specific project from the list
    deleteProjectItem(projectId) {
        const projectData = ProjectManager.loadProject(projectId);
        if (!projectData) {
            alert('Failed to load project.');
            return;
        }

        if (confirm(`Delete "${projectData.title}"?`)) {
            ProjectManager.deleteProject(projectId);

            // If this was the active project, clear it
            if (AppState.currentProject.id === projectId) {
                AppState.currentProject = {
                    id: '',
                    title: '',
                    material: 'Galvanized Steel',
                    gauge: 0.05,
                    jobNumber: '',
                    createdAt: '',
                    updatedAt: ''
                };
                this.hideProjectInfoBar();
            }

            this.refreshProjectList();
        }
    },

    // Show the project info bar
    showProjectInfoBar() {
        const bar = document.getElementById('project-info-bar');
        if (!bar) return;

        bar.style.display = 'block';
        document.getElementById('project-title-bar').textContent = AppState.currentProject.title;
        document.getElementById('project-job-bar').textContent = 'Job #' + (AppState.currentProject.jobNumber || '—');
        document.getElementById('project-material-bar').textContent = AppState.currentProject.material;
        document.getElementById('project-gauge-bar').textContent = 'Seam: ' + (AppState.currentProject.seamType || '—') + ' • Gauge: ' + FractionUtil.formatFraction(AppState.currentProject.gauge || 0.05);
    },

    // Hide the project info bar
    hideProjectInfoBar() {
        const bar = document.getElementById('project-info-bar');
        if (bar) bar.style.display = 'none';
    },

    // Update project info in the modal
    updateModalProjectInfo() {
        if (!AppState.currentProject.id) {
            document.getElementById('project-info-panel').style.display = 'none';
            return;
        }

        document.getElementById('project-info-panel').style.display = 'block';
        document.getElementById('project-title-display').textContent = AppState.currentProject.title;
        document.getElementById('project-job-display').textContent = AppState.currentProject.jobNumber || '—';
        document.getElementById('project-material-display').textContent = AppState.currentProject.material;
        document.getElementById('project-seam-display').textContent = AppState.currentProject.seamType || '—';
        document.getElementById('project-gauge-display').textContent = FractionUtil.formatFraction(AppState.currentProject.gauge || 0.05);
        document.getElementById('project-cutlist-count').textContent = AppState.cutlist.length;

        const updated = new Date(AppState.currentProject.updatedAt);
        document.getElementById('project-updated-display').textContent = updated.toLocaleDateString() + ' ' + updated.toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' });
    }
};

// ===== THREE.JS 3D PREVIEW =====
const ThreePreview = {
    dimensionLabels: [],
    init(container) {
        if (!container) return;
        
        const width = container.clientWidth || 300;
        const height = container.clientHeight || 250;
        
        // Scene
        const scene = new THREE.Scene();
        scene.background = new THREE.Color(0xf8fafc);
        
        // Camera (isometric)
        const aspect = width / height;
        const frustumSize = 80;
        const cameraSize = frustumSize / 2;
        const camera = new THREE.OrthographicCamera(
            -cameraSize * aspect, cameraSize * aspect,
            cameraSize, -cameraSize, 0.1, 1000
        );
        camera.position.set(50, 50, 50);
        camera.lookAt(0, 0, 0);
        
        // Renderer
        const renderer = new THREE.WebGLRenderer({ antialias: true });
        renderer.setSize(width, height);
        renderer.setPixelRatio(Math.min(window.devicePixelRatio, 2));
        renderer.setClearColor(0xf8fafc); // match scene background
        renderer.domElement.style.zIndex = '1';
        container.appendChild(renderer.domElement);
        
        // CSS2D Renderer for dimension labels
        const labelRenderer = new THREE.CSS2DRenderer();
        labelRenderer.setSize(width, height);
        labelRenderer.domElement.style.position = 'absolute';
        labelRenderer.domElement.style.top = '0';
        labelRenderer.domElement.style.left = '0';
        labelRenderer.domElement.style.zIndex = '3'; // on top of WebGL canvas
        labelRenderer.domElement.style.pointerEvents = 'none';
        labelRenderer.domElement.style.background = 'transparent';
        container.appendChild(labelRenderer.domElement);
        
        // Ensure the WebGL canvas fills the container properly
        renderer.domElement.style.position = 'absolute';
        renderer.domElement.style.top = '0';
        renderer.domElement.style.left = '0';
        renderer.domElement.style.width = '100%';
        renderer.domElement.style.height = '100%';
        
        // Ensure the container itself has no background that would hide the canvas
        container.style.background = 'transparent';
        
        // Store label renderer
        ThreePreview.labelRenderer = labelRenderer;
        
        // Controls
        const controls = new THREE.OrbitControls(camera, renderer.domElement);
        controls.enableDamping = true;
        controls.dampingFactor = 0.05;
        controls.enableZoom = true;
        controls.minZoom = 0.5;
        controls.maxZoom = 3;
        
        // Lights
        const ambientLight = new THREE.AmbientLight(0xffffff, 0.6);
        scene.add(ambientLight);
        
        const directionalLight = new THREE.DirectionalLight(0xffffff, 0.8);
        directionalLight.position.set(50, 50, 50);
        scene.add(directionalLight);
        
        const directionalLight2 = new THREE.DirectionalLight(0xffffff, 0.3);
        directionalLight2.position.set(-30, -30, 30);
        scene.add(directionalLight2);
        

        
        // Store references
        ThreePreview.scene = scene;
        ThreePreview.camera = camera;
        ThreePreview.renderer = renderer;
        ThreePreview.controls = controls;
        AppState.threeScene = scene;
        AppState.threeCamera = camera;
        AppState.threeRenderer = renderer;
        AppState.threeControls = controls;
        
        // Initial mesh
        this.updateMesh();
        
        // Start render loop
        const animate = () => {
            requestAnimationFrame(animate);
            controls.update();
            renderer.render(scene, camera);
            if (ThreePreview.labelRenderer) {
                ThreePreview.labelRenderer.render(scene, camera);
            }
        };
        animate();
        
        // Handle resize
        window.addEventListener('resize', () => {
            const w = container.clientWidth;
            const h = container.clientHeight;
            if (w > 0 && h > 0) {
                const aspect2 = w / h;
                camera.left = -cameraSize * aspect2;
                camera.right = cameraSize * aspect2;
                camera.updateProjectionMatrix();
                renderer.setSize(w, h);
                labelRenderer.setSize(w, h);
            }
        });
        
        console.log('Three.js 3D preview initialized');
    },
    
    updateMesh() {
        if (!ThreePreview.scene) return;
        
        // Remove old mesh
        if (AppState.threeMesh) {
            AppState.threeScene.remove(AppState.threeMesh);
        }
        
        const typeId = AppState.currentDuct.typeId;
        const dims = AppState.currentDuct.dimensions;
        let geometry, mesh, group;

        try {
            // Check for valid dimensions before creating geometry
            const hasValidH = dims.H > 0;
            const hasValidW = dims.W > 0;
            const hasValidL = dims.L > 0;

            switch (typeId) {
                case 'rectangular': {
                    // Hollow rectangular tube — sheet metal duct with thin walls
                    const wt = dims.wallThickness || 0.05; // wall thickness (0.05" = 16ga)
                    const outerW = dims.W;
                    const outerH = dims.H;
                    const outerL = dims.L;

                    // If any dimension is zero, show a placeholder wireframe box
                    if (!hasValidH || !hasValidW || !hasValidL) {
                        // Create a simple wireframe box as placeholder
                        const placeholderGeo = new THREE.BoxGeometry(8, 12, 24);
                        const placeholderEdges = new THREE.EdgesGeometry(placeholderGeo);
                        const placeholderLine = new THREE.LineSegments(placeholderEdges, new THREE.LineBasicMaterial({
                            color: 0x9ca3af,
                            linewidth: 1
                        }));
                        group = placeholderLine;
                        AppState.threeScene.add(group);
                        AppState.threeMesh = group;
                        // Clear dimension labels
                        ThreePreview.dimensionLabels.forEach(label => {
                            if (label.parent) label.parent.remove(label);
                        });
                        ThreePreview.dimensionLabels = [];
                        return;
                    }

                    // Inner dimensions (hollow part)
                    const innerW = Math.max(outerW - 2 * wt, 0);
                    const innerH = Math.max(outerH - 2 * wt, 0);

                    // Create extruded shape with outer rectangle minus inner rectangle (hole)
                    const shape = new THREE.Shape();
                    // Outer rectangle (counter-clockwise = solid)
                    shape.moveTo(-outerW / 2, -outerH / 2);
                    shape.lineTo(outerW / 2, -outerH / 2);
                    shape.lineTo(outerW / 2, outerH / 2);
                    shape.lineTo(-outerW / 2, outerH / 2);
                    shape.lineTo(-outerW / 2, -outerH / 2);

                    // Inner rectangle (clockwise = hole)
                    if (innerW > 0 && innerH > 0) {
                        const holePath = new THREE.Path();
                        holePath.moveTo(-innerW / 2, -innerH / 2);
                        holePath.lineTo(-innerW / 2, innerH / 2);
                        holePath.lineTo(innerW / 2, innerH / 2);
                        holePath.lineTo(innerW / 2, -innerH / 2);
                        holePath.lineTo(-innerW / 2, -innerH / 2);
                        shape.holes.push(holePath);
                    }

                    // Extrude along the Length axis (z-axis)
                    const extrudeSettings = {
                        steps: 1,
                        depth: outerL,
                        bevelEnabled: false
                    };
                    const extrudedGeo = new THREE.ExtrudeGeometry(shape, extrudeSettings);
                    geometry = extrudedGeo;
                    geometry.center();

                    const mat = new THREE.MeshPhongMaterial({
                        color: 0x3b82f6,
                        transparent: true,
                        opacity: 0.85,
                        side: THREE.DoubleSide,
                        shininess: 50
                    });
                    mesh = new THREE.Mesh(geometry, mat);

                    // Wireframe edges for structural outline
                    const edges = new THREE.EdgesGeometry(geometry);
                    const line = new THREE.LineSegments(edges, new THREE.LineBasicMaterial({
                        color: 0x1d4ed8,
                        linewidth: 2
                    }));
                    mesh.add(line);
                    mesh.castShadow = true;
                    group = mesh;

                    // ── Side A flange-out — outward-pointing flange at positive z end ──
                    const sideA = AppState.currentDuct.sideA || 'none';
                    const flangeA = AppState.currentDuct.flangeSizeA || 1;
                    const sideB = AppState.currentDuct.sideB || 'none';
                    const flangeB = AppState.currentDuct.flangeSizeB || 1;

                    // Shared material for flange pieces
                    const flangeMat = new THREE.MeshPhongMaterial({
                        color: 0x3b82f6,
                        transparent: true,
                        opacity: 0.85,
                        side: THREE.DoubleSide,
                        shininess: 50
                    });
                    const edgeMat = new THREE.LineBasicMaterial({
                        color: 0x1d4ed8,
                        linewidth: 2
                    });

                    // Side A flange-out — 90° outward fold at positive z end
                    if (sideA === 'flange' && flangeA > 0 && dims.H > 0 && dims.W > 0) {
                        const f = Math.min(flangeA, 10); // flap extends outward by this amount
                        const t = 0.05; // flap thickness (sheet metal gauge)
                        const fz = outerL / 2; // hinge line at the positive z end

                        // TOP flap (hinged at y=+H/2, folds UP 90° along +y)
                        const topGeo = new THREE.BoxGeometry(outerW, f, t);
                        const topMesh = new THREE.Mesh(topGeo, flangeMat);
                        topMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(topGeo), edgeMat));
                        topMesh.position.set(0, outerH / 2 + f / 2, fz);
                        topMesh.castShadow = true;
                        group.add(topMesh);

                        // BOTTOM flap (hinged at y=-H/2, folds DOWN 90° along -y)
                        const botGeo = new THREE.BoxGeometry(outerW, f, t);
                        const botMesh = new THREE.Mesh(botGeo, flangeMat);
                        botMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(botGeo), edgeMat));
                        botMesh.position.set(0, -outerH / 2 - f / 2, fz);
                        botMesh.castShadow = true;
                        group.add(botMesh);

                        // LEFT flap (hinged at x=-W/2, folds LEFT 90° along -x)
                        const leftGeo = new THREE.BoxGeometry(f, outerH, t);
                        const leftMesh = new THREE.Mesh(leftGeo, flangeMat);
                        leftMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(leftGeo), edgeMat));
                        leftMesh.position.set(-outerW / 2 - f / 2, 0, fz);
                        leftMesh.castShadow = true;
                        group.add(leftMesh);

                        // RIGHT flap (hinged at x=+W/2, folds RIGHT 90° along +x)
                        const rightGeo = new THREE.BoxGeometry(f, outerH, t);
                        const rightMesh = new THREE.Mesh(rightGeo, flangeMat);
                        rightMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(rightGeo), edgeMat));
                        rightMesh.position.set(outerW / 2 + f / 2, 0, fz);
                        rightMesh.castShadow = true;
                        group.add(rightMesh);
                    }

                    // Side B flange-out — 90° outward fold at negative z end
                    if (sideB === 'flange' && flangeB > 0 && dims.H > 0 && dims.W > 0) {
                        const f = Math.min(flangeB, 10);
                        const t = 0.05;
                        const fz = -outerL / 2; // hinge line at the negative z end

                        // TOP flap (hinged at y=+H/2, folds UP 90°)
                        const topGeo = new THREE.BoxGeometry(outerW, f, t);
                        const topMesh = new THREE.Mesh(topGeo, flangeMat);
                        topMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(topGeo), edgeMat));
                        topMesh.position.set(0, outerH / 2 + f / 2, fz);
                        topMesh.castShadow = true;
                        group.add(topMesh);

                        // BOTTOM flap (hinged at y=-H/2, folds DOWN 90°)
                        const botGeo = new THREE.BoxGeometry(outerW, f, t);
                        const botMesh = new THREE.Mesh(botGeo, flangeMat);
                        botMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(botGeo), edgeMat));
                        botMesh.position.set(0, -outerH / 2 - f / 2, fz);
                        botMesh.castShadow = true;
                        group.add(botMesh);

                        // LEFT flap (hinged at x=-W/2, folds LEFT 90°)
                        const leftGeo = new THREE.BoxGeometry(f, outerH, t);
                        const leftMesh = new THREE.Mesh(leftGeo, flangeMat);
                        leftMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(leftGeo), edgeMat));
                        leftMesh.position.set(-outerW / 2 - f / 2, 0, fz);
                        leftMesh.castShadow = true;
                        group.add(leftMesh);

                        // RIGHT flap (hinged at x=+W/2, folds RIGHT 90°)
                        const rightGeo = new THREE.BoxGeometry(f, outerH, t);
                        const rightMesh = new THREE.Mesh(rightGeo, flangeMat);
                        rightMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(rightGeo), edgeMat));
                        rightMesh.position.set(outerW / 2 + f / 2, 0, fz);
                        rightMesh.castShadow = true;
                        group.add(rightMesh);
                    }

                    // Side A flange-in — inward-pointing flange at positive z end
                    if (sideA === 'flange-in' && flangeA > 0 && dims.H > 0 && dims.W > 0) {
                        const f = Math.min(flangeA, 10); // flap extends inward by this amount
                        const t = 0.05; // flap thickness (sheet metal gauge)
                        const fz = outerL / 2; // hinge line at the positive z end

                        // TOP flap (hinged at y=+H/2, folds INWARD 90° along -y)
                        const topGeo = new THREE.BoxGeometry(outerW, f, t);
                        const topMesh = new THREE.Mesh(topGeo, flangeMat);
                        topMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(topGeo), edgeMat));
                        topMesh.position.set(0, outerH / 2 - f / 2, fz - t / 2);
                        topMesh.castShadow = true;
                        group.add(topMesh);

                        // BOTTOM flap (hinged at y=-H/2, folds INWARD 90° along +y)
                        const botGeo = new THREE.BoxGeometry(outerW, f, t);
                        const botMesh = new THREE.Mesh(botGeo, flangeMat);
                        botMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(botGeo), edgeMat));
                        botMesh.position.set(0, -outerH / 2 + f / 2, fz - t / 2);
                        botMesh.castShadow = true;
                        group.add(botMesh);

                        // LEFT flap (hinged at x=-W/2, folds INWARD 90° along +x)
                        const leftGeo = new THREE.BoxGeometry(f, outerH, t);
                        const leftMesh = new THREE.Mesh(leftGeo, flangeMat);
                        leftMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(leftGeo), edgeMat));
                        leftMesh.position.set(-outerW / 2 + f / 2, 0, fz - t / 2);
                        leftMesh.castShadow = true;
                        group.add(leftMesh);

                        // RIGHT flap (hinged at x=+W/2, folds INWARD 90° along -x)
                        const rightGeo = new THREE.BoxGeometry(f, outerH, t);
                        const rightMesh = new THREE.Mesh(rightGeo, flangeMat);
                        rightMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(rightGeo), edgeMat));
                        rightMesh.position.set(outerW / 2 - f / 2, 0, fz - t / 2);
                        rightMesh.castShadow = true;
                        group.add(rightMesh);
                    }

                    // Side B flange-in — inward-pointing flange at negative z end
                    if (sideB === 'flange-in' && flangeB > 0 && dims.H > 0 && dims.W > 0) {
                        const f = Math.min(flangeB, 10); // flap extends inward by this amount
                        const t = 0.05; // flap thickness (sheet metal gauge)
                        const fz = -outerL / 2; // hinge line at the negative z end

                        // TOP flap (hinged at y=+H/2, folds INWARD 90° along -y)
                        const topGeo = new THREE.BoxGeometry(outerW, f, t);
                        const topMesh = new THREE.Mesh(topGeo, flangeMat);
                        topMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(topGeo), edgeMat));
                        topMesh.position.set(0, outerH / 2 - f / 2, fz + t / 2);
                        topMesh.castShadow = true;
                        group.add(topMesh);

                        // BOTTOM flap (hinged at y=-H/2, folds INWARD 90° along +y)
                        const botGeo = new THREE.BoxGeometry(outerW, f, t);
                        const botMesh = new THREE.Mesh(botGeo, flangeMat);
                        botMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(botGeo), edgeMat));
                        botMesh.position.set(0, -outerH / 2 + f / 2, fz + t / 2);
                        botMesh.castShadow = true;
                        group.add(botMesh);

                        // LEFT flap (hinged at x=-W/2, folds INWARD 90° along +x)
                        const leftGeo = new THREE.BoxGeometry(f, outerH, t);
                        const leftMesh = new THREE.Mesh(leftGeo, flangeMat);
                        leftMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(leftGeo), edgeMat));
                        leftMesh.position.set(-outerW / 2 + f / 2, 0, fz + t / 2);
                        leftMesh.castShadow = true;
                        group.add(leftMesh);

                        // RIGHT flap (hinged at x=+W/2, folds INWARD 90° along -x)
                        const rightGeo = new THREE.BoxGeometry(f, outerH, t);
                        const rightMesh = new THREE.Mesh(rightGeo, flangeMat);
                        rightMesh.add(new THREE.LineSegments(new THREE.EdgesGeometry(rightGeo), edgeMat));
                        rightMesh.position.set(outerW / 2 - f / 2, 0, fz + t / 2);
                        rightMesh.castShadow = true;
                        group.add(rightMesh);
                    }

                    break;
                }
                default:
                    geometry = new THREE.BoxGeometry(10, 10, 10);
                    geometry.center();
                    const defMat = new THREE.MeshPhongMaterial({ color: 0x3b82f6, transparent: true, opacity: 0.75, side: THREE.DoubleSide });
                    mesh = new THREE.Mesh(geometry, defMat);
                    const defEdges = new THREE.EdgesGeometry(geometry);
                    const defLine = new THREE.LineSegments(defEdges, new THREE.LineBasicMaterial({ color: 0x1d4ed8, linewidth: 2 }));
                    mesh.add(defLine);
                    group = mesh;
            }
            
            if (group) {
                // Calculate bounding box and scale to fit in view
                if (geometry) {
                    const box = new THREE.Box3().setFromObject(mesh || group);
                    const size = box.getSize(new THREE.Vector3());
                    const maxDim = Math.max(size.x, size.y, size.z);
                    const scale = 40 / maxDim; // Scale to fit in ~40 unit view
                    group.scale.set(scale, scale, scale);
                } else if (group instanceof THREE.Group) {
                    // For complex groups (transition, tee), scale the whole group
                    const box = new THREE.Box3().setFromObject(group);
                    const size = box.getSize(new THREE.Vector3());
                    const maxDim = Math.max(size.x, size.y, size.z);
                    if (maxDim > 0) {
                        const scale = 40 / maxDim;
                        group.scale.set(scale, scale, scale);
                    }
                }
                
                AppState.threeScene.add(group);
                AppState.threeMesh = group;
                
                // Add CSS2D dimension labels
                ThreePreview.addDimensionLabelsCSS2D(group, dims, typeId);
            }
        } catch (e) {
            console.warn('Failed to create geometry:', e);
            // Fallback to simple box
            const fallbackGeo = new THREE.BoxGeometry(10, 10, 10);
            fallbackGeo.center();
            const fallbackMat = new THREE.MeshPhongMaterial({ color: 0xef4444, transparent: true, opacity: 0.5 });
            const fallbackMesh = new THREE.Mesh(fallbackGeo, fallbackMat);
            AppState.threeScene.add(fallbackMesh);
            AppState.threeMesh = fallbackMesh;
        }
    },
    
    addDimensionLabels(mesh, dims, typeId) {
        // Add small spheres at corners for reference
        const sphereGeo = new THREE.SphereGeometry(0.3, 8, 8);
        const sphereMat = new THREE.MeshPhongMaterial({ color: 0x10b981 });
        
        // Add spheres at key points
        const points = [
            new THREE.Vector3(0, 0, 0)
        ];
        
        points.forEach(point => {
            const sphere = new THREE.Mesh(sphereGeo, sphereMat);
            sphere.position.copy(point);
            mesh.add(sphere);
        });
    },
    
    addDimensionLabelsCSS2D(group, dims, typeId) {
        if (!ThreePreview.labelRenderer || !ThreePreview.scene) return;
        
        // Remove ALL previously created dimension labels from the scene
        ThreePreview.dimensionLabels.forEach(label => {
            if (label.parent) {
                label.parent.remove(label);
            }
        });
        ThreePreview.dimensionLabels = [];
        
        // Helper to create a label element
        const createLabel = (text, position) => {
            const labelDiv = document.createElement('div');
            labelDiv.className = 'dimension-label';
            labelDiv.style.cssText = `
                background: rgba(37, 99, 235, 0.9);
                color: #ffffff;
                padding: 3px 8px;
                border-radius: 4px;
                font-size: 11px;
                font-weight: 600;
                font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                white-space: nowrap;
                pointer-events: none;
                border: 1px solid rgba(255, 255, 255, 0.3);
                box-shadow: 0 2px 4px rgba(0, 0, 0, 0.3);
                user-select: none;
            `;
            labelDiv.textContent = text;
            
            const label = new THREE.CSS2DObject(labelDiv);
            label.position.copy(position);
            ThreePreview.dimensionLabels.push(label);
            return label;
        };
        
        // Helper to create a colored S/D label
        const createSDLabel = (letter, position, color) => {
            const labelDiv = document.createElement('div');
            labelDiv.className = 'dimension-label';
            const bgColor = color || 'rgba(239, 68, 68, 0.95)'; // red default
            labelDiv.style.cssText = `
                background: ${bgColor};
                color: #ffffff;
                padding: 4px 10px;
                border-radius: 6px;
                font-size: 14px;
                font-weight: 700;
                font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                white-space: nowrap;
                pointer-events: none;
                border: 2px solid rgba(255, 255, 255, 0.4);
                box-shadow: 0 2px 6px rgba(0, 0, 0, 0.4);
                user-select: none;
            `;
            labelDiv.textContent = letter;

            const label = new THREE.CSS2DObject(labelDiv);
            label.position.copy(position);
            ThreePreview.dimensionLabels.push(label);
            return label;
        };
        
        const box = new THREE.Box3().setFromObject(group);
        const size = box.getSize(new THREE.Vector3());
        const center = box.getCenter(new THREE.Vector3());

        // Label offset scales proportionally with the smallest duct dimension (in inches)
        // so labels stay close to the duct regardless of size
        const minDim = Math.min(dims.H || 1, dims.W || 1, dims.L || 1);
        const labelScale = Math.max(2, Math.min(12, Math.round(minDim * 0.25)));

        switch (typeId) {
            case 'rectangular': {
                const d = AppState.currentDuct;
                const sideA = d.sideA || 'none';
                const sideB = d.sideB || 'none';

                // Determine which dimension is S and which is D
                const heightIsS = (sideA === 'sd' || sideB === 'ds');
                const widthIsS = (sideA === 'ds' || sideB === 'sd');

                // H label (Height dimension) — always show dimension value
                group.add(createLabel(`${dims.H}"`, new THREE.Vector3(
                    center.x - size.x / 2 - labelScale,
                    center.y,
                    center.z + size.z / 2 + labelScale
                )));

                // Side A = S&D: Red S next to H, Red D next to W (on positive z face)
                if (sideA === 'sd') {
                    group.add(createSDLabel('S', new THREE.Vector3(
                        center.x - size.x / 2 - labelScale + labelScale,
                        center.y,
                        center.z + size.z / 2 + labelScale
                    ), 'rgba(239, 68, 68, 0.95)'));
                    group.add(createSDLabel('D', new THREE.Vector3(
                        center.x + labelScale,
                        center.y - size.y / 2 - labelScale,
                        center.z + size.z / 2 + labelScale
                    ), 'rgba(239, 68, 68, 0.95)'));
                }

                // Side B = S&D: Red S next to H, Red D next to W (on negative z face)
                if (sideB === 'sd') {
                    group.add(createSDLabel('S', new THREE.Vector3(
                        center.x - size.x / 2 - labelScale + labelScale,
                        center.y,
                        center.z - size.z / 2 - labelScale
                    ), 'rgba(239, 68, 68, 0.95)'));
                    group.add(createSDLabel('D', new THREE.Vector3(
                        center.x + labelScale,
                        center.y - size.y / 2 - labelScale,
                        center.z - size.z / 2 - labelScale
                    ), 'rgba(239, 68, 68, 0.95)'));
                }

                // Side A = D&S: Purple D next to H, Purple S next to W (swapped, on positive z face)
                if (sideA === 'ds') {
                    group.add(createSDLabel('D', new THREE.Vector3(
                        center.x - size.x / 2 - labelScale + labelScale,
                        center.y,
                        center.z + size.z / 2 + labelScale
                    ), 'rgba(168, 85, 247, 0.95)'));
                    group.add(createSDLabel('S', new THREE.Vector3(
                        center.x + labelScale,
                        center.y - size.y / 2 - labelScale,
                        center.z + size.z / 2 + labelScale
                    ), 'rgba(168, 85, 247, 0.95)'));
                }

                // Side B = D&S: Purple D next to H, Purple S next to W (swapped, on negative z face)
                if (sideB === 'ds') {
                    group.add(createSDLabel('D', new THREE.Vector3(
                        center.x - size.x / 2 - labelScale + labelScale,
                        center.y,
                        center.z - size.z / 2 - labelScale
                    ), 'rgba(168, 85, 247, 0.95)'));
                    group.add(createSDLabel('S', new THREE.Vector3(
                        center.x + labelScale,
                        center.y - size.y / 2 - labelScale,
                        center.z - size.z / 2 - labelScale
                    ), 'rgba(168, 85, 247, 0.95)'));
                }

                // W label (Width dimension) — always show dimension value
                group.add(createLabel(`${dims.W}"`, new THREE.Vector3(
                    center.x,
                    center.y - size.y / 2 - labelScale,
                    center.z + size.z / 2 + labelScale
                )));

                // L label along the length (top right corner of the duct)
                group.add(createLabel(`${dims.L}"`, new THREE.Vector3(
                    center.x + size.x / 2 + labelScale,
                    center.y + size.y / 2 + labelScale,
                    center.z
                )));

                // Side A and B connection labels on the duct faces
                const flangeA = d.flangeSizeA || 1;
                const flangeB = d.flangeSizeB || 1;

                const connLabel = (side, flangeSize) => {
                    if (!side || side === 'none') return null;
                    let text = side.charAt(0).toUpperCase() + side.slice(1);
                    if (side === 'flange' && flangeSize && flangeSize > 0) {
                        text += ` (${FractionUtil.formatFraction(flangeSize)}")`;
                    }
                    return text;
                };

                // Green A/B labels on the duct openings (above each end)
                const createOpeningLabel = (letter, position) => {
                    const labelDiv = document.createElement('div');
                    labelDiv.className = 'dimension-label';
                    labelDiv.style.cssText = `
                        background: rgba(34, 197, 94, 0.95);
                        color: #ffffff;
                        padding: 5px 12px;
                        border-radius: 8px;
                        font-size: 16px;
                        font-weight: 700;
                        font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                        white-space: nowrap;
                        pointer-events: none;
                        border: 2px solid rgba(255, 255, 255, 0.4);
                        box-shadow: 0 2px 8px rgba(0, 0, 0, 0.4);
                        user-select: none;
                    `;
                    labelDiv.textContent = letter;

                    const label = new THREE.CSS2DObject(labelDiv);
                    label.position.copy(position);
                    ThreePreview.dimensionLabels.push(label);
                    return label;
                };

                // Side A label — above the opening on the same end as the H/W dimensions (positive z face)
                // Shows for ANY active connection (flange-out, flange-in, sd, ds, raw)
                if (sideA && sideA !== 'none') {
                    group.add(createOpeningLabel('A', new THREE.Vector3(
                        0,
                        size.y / 2 + labelScale,
                        size.z / 2
                    )));
                }

                // Side B label — above the opening on the opposite end (negative z face)
                // Shows for ANY active connection (flange-out, flange-in, sd, ds, raw)
                if (sideB && sideB !== 'none') {
                    group.add(createOpeningLabel('B', new THREE.Vector3(
                        0,
                        size.y / 2 + labelScale,
                        -size.z / 2
                    )));
                }

                // White "Raw" label on the top flap of the opening when Raw is selected
                const createRawLabel = (position) => {
                    const labelDiv = document.createElement('div');
                    labelDiv.className = 'dimension-label';
                    labelDiv.style.cssText = `
                        background: rgba(255, 255, 255, 0.95);
                        color: #1a1a1a;
                        padding: 3px 10px;
                        border-radius: 6px;
                        font-size: 13px;
                        font-weight: 700;
                        font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif;
                        white-space: nowrap;
                        pointer-events: none;
                        border: 1px solid rgba(0, 0, 0, 0.15);
                        box-shadow: 0 1px 4px rgba(0, 0, 0, 0.2);
                        user-select: none;
                    `;
                    labelDiv.textContent = 'Raw';

                    const label = new THREE.CSS2DObject(labelDiv);
                    label.position.copy(position);
                    ThreePreview.dimensionLabels.push(label);
                    return label;
                };

                // Raw label at top edge of opening on the positive z face (Side A end)
                if (sideA === 'raw') {
                    group.add(createRawLabel(new THREE.Vector3(
                        0,
                        size.y / 2,
                        size.z / 2
                    )));
                }

                // Raw label at top edge of opening on the negative z face (Side B end)
                if (sideB === 'raw') {
                    group.add(createRawLabel(new THREE.Vector3(
                        0,
                        size.y / 2,
                        -size.z / 2
                    )));
                }

                // Note: Raw labels sit exactly on the edge (size.y / 2), so they stay flush
                // and don't need scaling — they're already tight against the opening.
                break;
            }
        }
    }
};

// ===== UI RENDERER =====
const UI = {
    getActiveScreen() {
        const screenEl = document.querySelector('.screen.active');
        return screenEl ? screenEl.id.replace('screen-', '') : 'input';
    },
    
    showScreen(screenName) {
        AppState.currentScreen = screenName;
        
        // Update screen visibility
        document.querySelectorAll('.screen').forEach(s => s.classList.remove('active'));
        const screenEl = document.getElementById(`screen-${screenName}`);
        if (screenEl) {
            screenEl.classList.add('active');
        }
        
        // Update tab buttons
        document.querySelectorAll('.tab-btn').forEach(btn => {
            btn.classList.remove('active');
            if (btn.dataset.screen === screenName) {
                btn.classList.add('active');
            }
        });

        // Always show badge
        const badge = document.getElementById('cutlist-count');
        if (badge && badge.style.display === 'none') {
            badge.style.display = '';
        }
        
        if (screenName === 'input') {
            this.updateFields();
            this.updatePreview();
        } else if (screenName === 'cutlist') {
            this.renderCutlist();
        }
    },
    
    updatePreview() {
        const typeId = AppState.currentDuct.typeId;
        const dims = AppState.currentDuct.dimensions;
        const d = AppState.currentDuct;
        const dimsValid = Utils.validateDuct(typeId, dims);
        const sidesValid = Utils.validateSideConnections(d.sideA, d.sideB);
        const quantityValid = d.quantity && d.quantity >= 1;
        const isValid = dimsValid && sidesValid && quantityValid;
        
        // Update 3D preview
        if (ThreePreview.scene) {
            ThreePreview.updateMesh();
        }
        
        // Update preview label
        const previewLabel = document.getElementById('preview-label');
        if (previewLabel) {
            if (!isValid && (dims.H === 0 || dims.W === 0 || dims.L === 0)) {
                previewLabel.textContent = 'Enter dimensions to see the 3D model';
            } else {
                const ductType = AppState.ductTypes.find(dt => dt.id === typeId);
                previewLabel.textContent = ductType ? ductType.name : '3D Preview';
            }
            previewLabel.style.display = 'block';
        }
        
        // Update status badge with specific error messages
        const statusBadge = document.getElementById('status-badge');
        if (statusBadge) {
            statusBadge.className = `status-badge ${isValid ? 'valid' : 'invalid'}`;
            if (isValid) {
                statusBadge.textContent = '✓ Valid - Ready to add';
            } else {
                const errors = Utils.getValidationErrors();
                // List all pending items (notes and label excluded from verification)
                const pending = [];
                if (errors.includes('dimensions')) pending.push('Dimensions');
                if (errors.includes('sideA')) pending.push('Side A connection');
                if (errors.includes('sideB')) pending.push('Side B connection');
                if (errors.includes('quantity')) pending.push('Quantity');
                statusBadge.textContent = `✗ Invalid — ${pending.join(', ')}`;
            }
        }
        
        // Update button states
        const addBtn = document.getElementById('btn-add-to-cutlist');
        if (addBtn) {
            addBtn.disabled = !isValid;
            if (isValid) {
                addBtn.classList.add('ready');
            } else {
                addBtn.classList.remove('ready');
            }
        }
    },
    
    updateFields() {
        const d = AppState.currentDuct;
        const typeId = d.typeId;
        
        // Update dimension fields based on duct type
        const dimensionFields = document.querySelectorAll('[id^="dim-"]');
        const dims = d.dimensions || {};
        dimensionFields.forEach(field => {
            const param = field.id.replace('dim-', '');
            if (dims[param] !== undefined) {
                const val = dims[param];
                // Show empty for 0, otherwise show the fraction
                field.value = val === 0 ? '' : (FractionUtil.isFractional(val) ? FractionUtil.formatFraction(val) : val.toString());
                field.style.display = 'block';
                // Also show the parent container (which holds the ruler button)
                const container = field.closest('div[style*="flex"]');
                if (container) container.style.display = 'flex';
            } else {
                field.style.display = 'none';
                // Also hide the parent container to remove the orphaned ruler button
                const container = field.closest('div[style*="flex"]');
                if (container) container.style.display = 'none';
            }
        });
        
        // Show/hide dimension labels
        document.querySelectorAll('[id^="label-dim-"]').forEach(label => {
            const param = label.id.replace('label-dim-', '');
            label.style.display = dims[param] !== undefined ? 'block' : 'none';
        });

        // Update other fields
        const quantityInput = document.getElementById('input-quantity');
        const labelInput = document.getElementById('input-label');
        const sideASelect = document.getElementById('input-side-a');
        const sideBSelect = document.getElementById('input-side-b');
        const flangeSizeAInput = document.getElementById('input-flange-size-a');
        const flangeSizeBInput = document.getElementById('input-flange-size-b');
        const notesInput = document.getElementById('input-notes');
        
        if (quantityInput) quantityInput.value = d.quantity;
        
        // Update label mode select and custom label group
        const labelModeSelect = document.getElementById('input-label-mode');
        const customLabelGroup = document.getElementById('group-custom-label');
        if (labelModeSelect) labelModeSelect.value = d.labelMode || 'auto';
        if (customLabelGroup) {
            customLabelGroup.style.display = (d.labelMode || 'auto') === 'custom' ? 'block' : 'none';
        }
        if (labelInput) labelInput.value = d.label;
        
        // Side A connection
        if (sideASelect) sideASelect.value = d.sideA || 'none';
        const flangeGroupA = document.getElementById('group-flange-size-a');
        if (flangeGroupA) {
            flangeGroupA.style.display = (d.sideA || 'none') === 'flange' || (d.sideA || 'none') === 'flange-in' ? 'block' : 'none';
        }
        if (flangeSizeAInput) flangeSizeAInput.value = d.flangeSizeA || 1;
        
        // Side B connection
        if (sideBSelect) sideBSelect.value = d.sideB || 'none';
        const flangeGroupB = document.getElementById('group-flange-size-b');
        if (flangeGroupB) {
            flangeGroupB.style.display = (d.sideB || 'none') === 'flange' || (d.sideB || 'none') === 'flange-in' ? 'block' : 'none';
        }
        if (flangeSizeBInput) flangeSizeBInput.value = d.flangeSizeB || 1;
        
        if (notesInput) notesInput.value = d.notes;

        // Project metadata fields removed from main UI — only used in project modal
        
        // Update preview
        UI.updatePreview();
    },
    
    renderCutlist() {
        const container = document.getElementById('cutlist-items');
        const emptyState = document.getElementById('empty-state');
        const cutlistCount = document.getElementById('cutlist-count');
        
        if (cutlistCount) {
            cutlistCount.textContent = AppState.cutlist.length;
        }
        
        if (AppState.cutlist.length === 0) {
            container.innerHTML = '';
            emptyState.style.display = 'block';
            return;
        }
        
        emptyState.style.display = 'none';
        
        const html = AppState.cutlist.map((item, index) => `
            <div class="cutlist-item" data-id="${item.id}" draggable="true" data-index="${index}">
                <div class="cutlist-item-header">
                    <div>
                        <span class="cutlist-item-type">${item.typeName}</span>
                        ${item.label ? `<span class="cutlist-item-label">"${item.label}"</span>` : ''}
                    </div>
                    <div class="cutlist-item-actions">
                        <button class="btn-icon move-up" onclick="UI.moveItem('${item.id}', -1)" title="Move Up">↑</button>
                        <button class="btn-icon move-down" onclick="UI.moveItem('${item.id}', 1)" title="Move Down">↓</button>
                        <button class="btn-icon edit" onclick="UI.editItem('${item.id}')" title="Edit">✏️</button>
                        <button class="btn-icon delete" onclick="UI.deleteItem('${item.id}')" title="Delete">🗑️</button>
                    </div>
                </div>
                <div class="cutlist-item-details">
                    <span class="quantity" style="flex: 0 0 auto !important;">Qty: ${item.quantity}</span>
                    <span class="dimensions" style="flex: 0 0 auto !important; min-width: 0 !important; max-width: none !important;">${item.dimensions}</span>
                    ${(item.sideA && item.sideA !== 'none') && (item.sideB && item.sideB !== 'none') ? `<span class="connection-fraction"><span class="conn-top">${item.sideA === 'flange' ? FractionUtil.formatFraction(item.flangeSizeA) + '" Flange Out' : item.sideA === 'flange-in' ? FractionUtil.formatFraction(item.flangeSizeA) + '" Flange In' : item.sideA === 'sd' ? 'S&D' : item.sideA === 'ds' ? 'D&S' : item.sideA.charAt(0).toUpperCase() + item.sideA.slice(1)}</span> / <span class="conn-bottom">${item.sideB === 'flange' ? FractionUtil.formatFraction(item.flangeSizeB) + '" Flange Out' : item.sideB === 'flange-in' ? FractionUtil.formatFraction(item.flangeSizeB) + '" Flange In' : item.sideB === 'sd' ? 'S&D' : item.sideB === 'ds' ? 'D&S' : item.sideB.charAt(0).toUpperCase() + item.sideB.slice(1)}</span></span>` : (item.sideA && item.sideA !== 'none' ? `<span class="connection">A: ${item.sideA === 'flange' ? FractionUtil.formatFraction(item.flangeSizeA) + '" Flange Out' : item.sideA === 'flange-in' ? FractionUtil.formatFraction(item.flangeSizeA) + '" Flange In' : item.sideA === 'sd' ? 'S&D' : item.sideA === 'ds' ? 'D&S' : item.sideA.charAt(0).toUpperCase() + item.sideA.slice(1)}</span>` : (item.sideB && item.sideB !== 'none' ? `<span class="connection">B: ${item.sideB === 'flange' ? FractionUtil.formatFraction(item.flangeSizeB) + '" Flange Out' : item.sideB === 'flange-in' ? FractionUtil.formatFraction(item.flangeSizeB) + '" Flange In' : item.sideB === 'sd' ? 'S&D' : item.sideB === 'ds' ? 'D&S' : item.sideB.charAt(0).toUpperCase() + item.sideB.slice(1)}</span>` : ''))}
                    ${item.notes ? `<span class="notes">${item.notes}</span>` : ''}
                </div>
            </div>
        `).join('');
        
        container.innerHTML = html;
        
        // Update project modal info if active
        if (AppState.currentProject.id) {
            ProjectUI.updateModalProjectInfo();
        }
    },
    
    editItem(id) {
        const item = AppState.cutlist.find(i => i.id === id);
        if (!item) return;
        
        const modal = document.getElementById('edit-item-modal');
        if (!modal) return;
        
        // Store the item being edited
        AppState.editingItemId = id;
        
        // Populate form fields
        const typeSelect = document.getElementById('edit-type');
        if (typeSelect) typeSelect.value = item.typeId || 'rectangular';
        
        const quantityInput = document.getElementById('edit-quantity');
        if (quantityInput) quantityInput.value = item.quantity || 1;
        
        ['H', 'W', 'L'].forEach(param => {
            const input = document.getElementById(`edit-dim-${param}`);
            const dims = item.dimensionsObj || item.dimensions;
            if (input && dims && dims[param] !== undefined) {
                const val = dims[param];
                input.value = val === 0 ? '' : (FractionUtil.isFractional(val) ? FractionUtil.formatFraction(val) : val.toString());
                input.style.display = 'block';
            }
        });
        
        const sideASelect = document.getElementById('edit-side-a');
        const sideBSelect = document.getElementById('edit-side-b');
        if (sideASelect) sideASelect.value = item.sideA || 'none';
        if (sideBSelect) sideBSelect.value = item.sideB || 'none';
        
        ['A', 'B'].forEach((side, idx) => {
            const flangeInput = document.getElementById(`edit-flange-${side.toLowerCase()}`);
            const flangeGroup = document.getElementById(`edit-flange-group-${side.toLowerCase()}`);
            const sideVal = idx === 0 ? (item.sideA || 'none') : (item.sideB || 'none');
            const flangeSize = idx === 0 ? (item.flangeSizeA || 1) : (item.flangeSizeB || 1);
            if (flangeInput) flangeInput.value = flangeSize || 1;
            if (flangeGroup) {
                if (sideVal === 'flange' || sideVal === 'flange-in') {
                    flangeGroup.style.display = 'block';
                    flangeGroup.classList.add('show');
                } else {
                    flangeGroup.style.display = 'none';
                    flangeGroup.classList.remove('show');
                }
            }
        });
        
        const notesInput = document.getElementById('edit-notes');
        if (notesInput) notesInput.value = item.notes || '';
        
        // Show modal
        modal.style.display = 'flex';
    },
    
    saveEditedItem() {
        const id = AppState.editingItemId;
        if (!id) return;
        
        const itemIndex = AppState.cutlist.findIndex(i => i.id === id);
        if (itemIndex === -1) return;
        
        // Get form values
        const typeId = document.getElementById('edit-type').value || 'rectangular';
        const quantity = parseInt(document.getElementById('edit-quantity').value) || 1;
        
        const dimensions = {};
        ['H', 'W', 'L'].forEach(param => {
            const input = document.getElementById(`edit-dim-${param}`);
            dimensions[param] = Utils.parseDimension(input.value);
        });
        
        const sideA = document.getElementById('edit-side-a').value || 'none';
        const sideB = document.getElementById('edit-side-b').value || 'none';
        
        const flangeSizeA = sideA === 'flange' || sideA === 'flange-in' ? 
            (Utils.parseDimension(document.getElementById('edit-flange-a').value) || 1) : 0;
        const flangeSizeB = sideB === 'flange' || sideB === 'flange-in' ? 
            (Utils.parseDimension(document.getElementById('edit-flange-b').value) || 1) : 0;
        
        const notes = document.getElementById('edit-notes').value;
        
        // Get existing item and update it
        const item = AppState.cutlist[itemIndex];
        item.typeId = typeId;
        item.dimensionsObj = {...dimensions};
        item.dimensions = Utils.formatDimensions(dimensions, undefined, true);
        item.quantity = quantity;
        item.sideA = sideA;
        item.sideB = sideB;
        item.flangeSizeA = flangeSizeA;
        item.flangeSizeB = flangeSizeB;
        item.notes = notes;
        
        // Re-render cutlist
        UI.renderCutlist();
        Utils.saveToLocalStorage();
        
        // Close modal
        const modal = document.getElementById('edit-item-modal');
        if (modal) modal.style.display = 'none';
        
        // Clear editing ID
        AppState.editingItemId = null;
    },
    
    deleteItem(id) {
        if (confirm('Delete this item from the cutlist?')) {
            AppState.cutlist = AppState.cutlist.filter(i => i.id !== id);
            Utils.saveToLocalStorage();
            UI.renderCutlist();
        }
    },
    
    moveItem(id, direction) {
        const index = AppState.cutlist.findIndex(i => i.id === id);
        if (index === -1) return;
        
        const newIndex = index + direction;
        if (newIndex < 0 || newIndex >= AppState.cutlist.length) return;
        
        // Swap items
        const temp = AppState.cutlist[index];
        AppState.cutlist[index] = AppState.cutlist[newIndex];
        AppState.cutlist[newIndex] = temp;
        
        Utils.saveToLocalStorage();
        UI.renderCutlist();
    },
    
    addCutlistItem() {
        const d = AppState.currentDuct;
        const typeId = d.typeId;
        const dims = d.dimensions;
        
        if (!Utils.validateDuct(typeId, dims)) {
            alert('Please fill in all dimensions correctly.');
            return;
        }
        
        if (!Utils.validateSideConnections(d.sideA, d.sideB)) {
            const errors = Utils.getValidationErrors();
            let message = 'Please complete all required fields before adding:\n';
            if (errors.includes('sideA')) message += '• Side A connection is not set (cannot be "None")\n';
            if (errors.includes('sideB')) message += '• Side B connection is not set (cannot be "None")';
            alert(message);
            return;
        }
        
        const ductType = AppState.ductTypes.find(dt => dt.id === typeId);
        
        // Determine the label for this item
        let itemLabel = d.label;
        if (d.labelMode === 'auto') {
            // Count existing items and assign the next number
            const existingLabels = AppState.cutlist.filter(i => i.label && /^#\d+$/.test(i.label));
            const nextNum = existingLabels.length + 1;
            itemLabel = '#' + nextNum;
        }
        
        const item = {
            id: Utils.generateId(),
            typeId: typeId,
            typeName: ductType ? ductType.name : 'Unknown',
            dimensions: Utils.formatDimensions(dims, typeId, true),
            dimensionsObj: {...dims},
            quantity: d.quantity,
            label: itemLabel,
            labelMode: d.labelMode,
            sideA: d.sideA || 'none',
            flangeSizeA: d.flangeSizeA || 1,
            sideB: d.sideB || 'none',
            flangeSizeB: d.flangeSizeB || 1,
            wallThickness: d.wallThickness,
            notes: d.notes,
            projectId: AppState.currentProject.id || ''
        };
        
        AppState.cutlist.push(item);
        Utils.saveToLocalStorage();
        UI.renderCutlist();
        
        // Show success feedback
        const btn = document.getElementById('btn-add-to-cutlist');
        if (btn) {
            btn.classList.add('added');
            setTimeout(() => btn.classList.remove('added'), 1000);
        }
    },
    
    // Helper: show/hide flange size inputs based on connection type
    updateEditFlangeFields() {
        const sideA = document.getElementById('edit-side-a')?.value || 'none';
        const sideB = document.getElementById('edit-side-b')?.value || 'none';
        const groupA = document.getElementById('edit-flange-group-a');
        const groupB = document.getElementById('edit-flange-group-b');
        if (groupA) {
            groupA.style.display = (sideA === 'flange' || sideA === 'flange-in') ? 'block' : 'none';
            groupA.classList.toggle('show', sideA === 'flange' || sideA === 'flange-in');
        }
        if (groupB) {
            groupB.style.display = (sideB === 'flange' || sideB === 'flange-in') ? 'block' : 'none';
            groupB.classList.toggle('show', sideB === 'flange' || sideB === 'flange-in');
        }
    }
};

// ===== EVENT HANDLERS =====
const Events = {
    init() {
        // Duct type selector
        const ductTypeSelect = document.getElementById('select-duct-type');
        if (ductTypeSelect) {
            ductTypeSelect.addEventListener('change', (e) => {
                const newTypeId = e.target.value;
                // Save current dimensions before switching
                if (AppState.currentDuct.typeId !== newTypeId) {
                    AppState.currentDuct.typeId = newTypeId;
                    AppState.currentDuct.dimensions = {};
                    UI.updateFields();
                }
            });
        }
        
        // Dimension inputs — real-time update on every keystroke
        ['H', 'W', 'L'].forEach(param => {
            const input = document.getElementById(`dim-${param}`);
            if (input) {
                // Use both input and change events for maximum compatibility
                ['input', 'change', 'blur'].forEach(evt => {
                    input.addEventListener(evt, (e) => {
                        const val = Utils.parseDimension(e.target.value);
                        if (AppState.currentDuct.dimensions[param] !== val) {
                            AppState.currentDuct.dimensions[param] = val;
                            UI.updatePreview();
                        }
                    });
                });
            }
        });
        
        // Quantity
        const quantityInput = document.getElementById('input-quantity');
        if (quantityInput) {
            quantityInput.addEventListener('input', (e) => {
                AppState.currentDuct.quantity = parseInt(e.target.value) || 1;
                UI.updatePreview();
            });
        }
        
        // Label mode
        const labelModeSelect = document.getElementById('input-label-mode');
        if (labelModeSelect) {
            labelModeSelect.addEventListener('change', (e) => {
                AppState.currentDuct.labelMode = e.target.value;
                const customLabelGroup = document.getElementById('group-custom-label');
                if (customLabelGroup) {
                    customLabelGroup.style.display = e.target.value === 'custom' ? 'block' : 'none';
                }
            });
        }
        
        // Custom label input
        const labelInput = document.getElementById('input-label');
        if (labelInput) {
            labelInput.addEventListener('input', (e) => {
                AppState.currentDuct.label = e.target.value;
            });
        }
        
        // Connection type
        const connectionSelect = document.getElementById('input-connection');
        // Side A connection
        const sideASelect = document.getElementById('input-side-a');
        if (sideASelect) {
            sideASelect.addEventListener('change', (e) => {
                AppState.currentDuct.sideA = e.target.value;
                const flangeGroupA = document.getElementById('group-flange-size-a');
                if (flangeGroupA) {
                    flangeGroupA.style.display = (e.target.value === 'flange' || e.target.value === 'flange-in') ? 'block' : 'none';
                }
                UI.updatePreview();
            });
        }
        
        // Side A flange size
        const flangeSizeAInput = document.getElementById('input-flange-size-a');
        if (flangeSizeAInput) {
            flangeSizeAInput.addEventListener('input', (e) => {
                AppState.currentDuct.flangeSizeA = Utils.parseDimension(e.target.value);
                if (ThreePreview.scene) {
                    ThreePreview.updateMesh();
                }
            });
        }
        
        // Side B connection
        const sideBSelect = document.getElementById('input-side-b');
        if (sideBSelect) {
            sideBSelect.addEventListener('change', (e) => {
                AppState.currentDuct.sideB = e.target.value;
                const flangeGroupB = document.getElementById('group-flange-size-b');
                if (flangeGroupB) {
                    flangeGroupB.style.display = (e.target.value === 'flange' || e.target.value === 'flange-in') ? 'block' : 'none';
                }
                UI.updatePreview();
            });
        }
        
        // Side B flange size
        const flangeSizeBInput = document.getElementById('input-flange-size-b');
        if (flangeSizeBInput) {
            flangeSizeBInput.addEventListener('input', (e) => {
                AppState.currentDuct.flangeSizeB = Utils.parseDimension(e.target.value);
                if (ThreePreview.scene) {
                    ThreePreview.updateMesh();
                }
            });
        }
        
        // Notes
        const notesInput = document.getElementById('input-notes');
        if (notesInput) {
            notesInput.addEventListener('input', (e) => {
                AppState.currentDuct.notes = e.target.value;
                UI.updatePreview();
            });
        }
        
        // Add to cutlist button
        const addBtn = document.getElementById('btn-add-to-cutlist');
        if (addBtn) {
            addBtn.addEventListener('click', () => {
                UI.addCutlistItem();
            });
        }
        
        // Clear All button — resets all form fields to defaults
        const clearAllBtn = document.getElementById('btn-clear-all');
        if (clearAllBtn) {
            clearAllBtn.addEventListener('click', () => {
                // Reset dimension inputs to "0"
                const dimInputs = document.querySelectorAll('.dim-fraction');
                dimInputs.forEach(input => { input.value = '0'; });
                
                // Reset quantity to 1
                const quantityInput = document.getElementById('input-quantity');
                if (quantityInput) quantityInput.value = 1;
                
                // Reset label mode to auto
                const labelMode = document.getElementById('input-label-mode');
                if (labelMode) labelMode.value = 'auto';
                
                // Hide custom label group
                const customLabelGroup = document.getElementById('group-custom-label');
                if (customLabelGroup) customLabelGroup.style.display = 'none';
                
                // Reset custom label input
                const labelInput = document.getElementById('input-label');
                if (labelInput) labelInput.value = '';
                
                // Reset side A / side B connections to "none"
                const sideA = document.getElementById('input-side-a');
                if (sideA) sideA.value = 'none';
                
                const sideB = document.getElementById('input-side-b');
                if (sideB) sideB.value = 'none';
                
                // Reset flange size inputs to "1" and hide flange groups
                const flangeSizeA = document.getElementById('input-flange-size-a');
                if (flangeSizeA) flangeSizeA.value = '1';
                
                const flangeSizeB = document.getElementById('input-flange-size-b');
                if (flangeSizeB) flangeSizeB.value = '1';
                
                const flangeGroupA = document.getElementById('group-flange-size-a');
                if (flangeGroupA) flangeGroupA.style.display = 'none';
                
                const flangeGroupB = document.getElementById('group-flange-size-b');
                if (flangeGroupB) flangeGroupB.style.display = 'none';
                
                // Reset notes
                const notes = document.getElementById('input-notes');
                if (notes) notes.value = '';
                
                // Update app state
                AppState.currentDuct.dimensions = { H: 0, W: 0, L: 0 };
                AppState.currentDuct.quantity = 1;
                AppState.currentDuct.sideA = 'none';
                AppState.currentDuct.sideB = 'none';
                AppState.currentDuct.flangeSizeA = 1;
                AppState.currentDuct.flangeSizeB = 1;
                AppState.currentDuct.labelMode = 'auto';
                AppState.currentDuct.label = '';
                AppState.currentDuct.notes = '';
                
                // Re-render 3D preview and validation
                ThreePreview.render();
                UI.updateStatusBadge();
                UI.toggleFlangeSizeFields();
            });
        }
        
        // Screen navigation buttons (tabs)
        document.querySelectorAll('.tab-btn').forEach(btn => {
            btn.addEventListener('click', () => {
                const screenName = btn.dataset.screen;
                if (screenName) {
                    UI.showScreen(screenName);
                }
            });
        });
        
        // Hamburger menu
        const hamburgerBtn = document.getElementById('hamburger-btn');
        const hamburgerMenu = document.getElementById('hamburger-menu');
        if (hamburgerBtn && hamburgerMenu) {
            hamburgerBtn.addEventListener('click', (e) => {
                e.stopPropagation();
                hamburgerMenu.classList.toggle('open');
            });
            document.addEventListener('click', () => {
                hamburgerMenu.classList.remove('open');
            });
        }
        
        // Print Export button (inside hamburger menu) → open print preview
        const exportPdfBtn = document.getElementById('btn-export-pdf');
        if (exportPdfBtn) {
            exportPdfBtn.addEventListener('click', (e) => {
                e.stopPropagation();
                PrintPreview.open();
                if (hamburgerMenu) hamburgerMenu.classList.remove('open');
            });
        }

        // ===== Print Preview Event Handlers =====
        // Close button
        const printCloseBtn = document.getElementById('btn-print-preview-close');
        if (printCloseBtn) {
            printCloseBtn.addEventListener('click', () => PrintPreview.close());
        }

        // Print button
        const printPrintBtn = document.getElementById('btn-print-preview-print');
        if (printPrintBtn) {
            printPrintBtn.addEventListener('click', () => PrintPreview.print());
        }

        // Sort by dropdown
        const printSortBy = document.getElementById('print-sort-by');
        if (printSortBy) {
            printSortBy.addEventListener('change', (e) => {
                PrintPreview.sortBy = e.target.value;
                PrintPreview.render();
            });
        }

        // Sort direction dropdown
        const printSortDir = document.getElementById('print-sort-dir');
        if (printSortDir) {
            printSortDir.addEventListener('change', (e) => {
                PrintPreview.sortDir = e.target.value;
                PrintPreview.render();
            });
        }

        // Filter by dropdown
        const printFilterBy = document.getElementById('print-filter-by');
        if (printFilterBy) {
            printFilterBy.addEventListener('change', (e) => {
                PrintPreview.filterBy = e.target.value;
                PrintPreview.filterValue = 'all';
                const filterValueSelect = document.getElementById('print-filter-value');
                if (filterValueSelect) filterValueSelect.value = 'all';
                PrintPreview.updateFilterDropdown();
                PrintPreview.render();
            });
        }

        // Filter value dropdown
        const printFilterValue = document.getElementById('print-filter-value');
        if (printFilterValue) {
            printFilterValue.addEventListener('change', (e) => {
                PrintPreview.filterValue = e.target.value;
                PrintPreview.render();
            });
        }

        // Clear filters button
        const printClearFilters = document.getElementById('btn-clear-filters');
        if (printClearFilters) {
            printClearFilters.addEventListener('click', () => {
                PrintPreview.filterBy = 'none';
                PrintPreview.filterValue = 'all';
                const filterBySelect = document.getElementById('print-filter-by');
                const filterValueSelect = document.getElementById('print-filter-value');
                if (filterBySelect) filterBySelect.value = 'none';
                if (filterValueSelect) filterValueSelect.value = 'all';
                PrintPreview.render();
            });
        }

        // Scale dropdown
        const printScale = document.getElementById('print-scale');
        if (printScale) {
            printScale.addEventListener('change', (e) => {
                PrintPreview.scale = parseFloat(e.target.value);
                PrintPreview.render();
            });
        }

        // Reset scale button
        const btnResetScale = document.getElementById('btn-reset-scale');
        if (btnResetScale) {
            btnResetScale.addEventListener('click', () => {
                PrintPreview.scale = 0.75;
                const scaleSelect = document.getElementById('print-scale');
                if (scaleSelect) scaleSelect.value = '0.3';
                PrintPreview.render();
            });
        }

        // ===== Edit Item Modal Event Handlers =====
        const editModalClose = document.getElementById('edit-modal-close');
        if (editModalClose) {
            editModalClose.addEventListener('click', () => {
                const modal = document.getElementById('edit-item-modal');
                if (modal) modal.style.display = 'none';
                AppState.editingItemId = null;
            });
        }

        const editModalCancel = document.getElementById('edit-modal-cancel');
        if (editModalCancel) {
            editModalCancel.addEventListener('click', () => {
                const modal = document.getElementById('edit-item-modal');
                if (modal) modal.style.display = 'none';
                AppState.editingItemId = null;
            });
        }

        const editModalSave = document.getElementById('edit-modal-save');
        if (editModalSave) {
            editModalSave.addEventListener('click', () => {
                UI.saveEditedItem();
            });
        }

        // Side A/B selects for flange size visibility
        const editSideA = document.getElementById('edit-side-a');
        const editSideB = document.getElementById('edit-side-b');
        if (editSideA) {
            editSideA.addEventListener('change', UI.updateEditFlangeFields);
        }
        if (editSideB) {
            editSideB.addEventListener('change', UI.updateEditFlangeFields);
        }
        
        // Export CSV (removed)
        
        // Clear cutlist
        const clearBtn = document.getElementById('btn-clear-cutlist');
        if (clearBtn) {
            clearBtn.addEventListener('click', () => {
                if (confirm('Are you sure you want to clear the entire cutlist?')) {
                    AppState.cutlist = [];
                    Utils.saveToLocalStorage();
                    UI.renderCutlist();
                }
            });
        }
        
        // Search/filter
        const searchInput = document.getElementById('cutlist-search');
        if (searchInput) {
            searchInput.addEventListener('input', (e) => {
                Events.filterCutlist(e.target.value);
            });
        }

        // Project manage button
        const btnProject = document.getElementById('btn-project-manage');
        if (btnProject) {
            btnProject.addEventListener('click', () => {
                ProjectUI.openManageModal();
            });
        }
        
        // Import project file
        const importFile = document.getElementById('import-project-file');
        if (importFile) {
            importFile.addEventListener('change', (e) => {
                const file = e.target.files[0];
                if (!file) return;
                const reader = new FileReader();
                reader.onload = (ev) => {
                    const success = ProjectManager.importProject(ev.target.result);
                    if (success) {
                        ProjectUI.refreshProjectList();
                        alert('Project imported successfully!');
                    } else {
                        alert('Failed to import project. Check the file format.');
                    }
                };
                reader.readAsText(file);
                // Reset input
                importFile.value = '';
            });
        }
    },
    
    filterCutlist(query) {
        const filtered = AppState.cutlist.filter(item => {
            const searchStr = (
                item.typeName.toLowerCase() +
                ' ' + item.dimensions.toLowerCase() +
                ' ' + (item.label || '').toLowerCase() +
                ' ' + item.connectionType.toLowerCase() +
                ' ' + (item.notes || '').toLowerCase()
            ).toLowerCase();
            return searchStr.includes(query.toLowerCase());
        });
        
        // Temporarily replace cutlist with filtered view
        const original = AppState.cutlist;
        AppState.cutlist = filtered;
        UI.renderCutlist();
        AppState.cutlist = original;
    },
    
    exportCSV() {
        if (AppState.cutlist.length === 0) {
            alert('Cutlist is empty - nothing to export.');
            return;
        }
        
        const headers = ['Type', 'Dimensions', 'Quantity', 'Label', 'Connection', 'Flange', 'Notes'];
        const rows = AppState.cutlist.map(item => [
            item.typeName,
            item.dimensions,
            item.quantity,
            item.label || '',
            item.connectionType,
            item.flangeSize || '',
            item.notes || ''
        ]);
        
        const csvContent = [
            headers.join(','),
            ...rows.map(row => row.map(cell => `"${cell}"`).join(','))
        ].join('\n');
        
        const blob = new Blob([csvContent], { type: 'text/csv;charset=utf-8;' });
        const link = document.createElement('a');
        const url = URL.createObjectURL(blob);
        link.setAttribute('href', url);
        link.setAttribute('download', `hvac_cutlist_${new Date().toISOString().split('T')[0]}.csv`);
        link.style.visibility = 'hidden';
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        
        alert('CSV exported successfully!');
    }
};

// ===== FRACTION RULER =====
const FractionRuler = {
    activeInput: null,
    wholeNumber: 0,
    pixelsPerInch: 160,
    isDragging: false,
    startX: 0,
    startScroll: 0,

    init() {
        // Open ruler on button click
        document.querySelectorAll('.fraction-ruler-btn').forEach(btn => {
            btn.addEventListener('click', (e) => {
                e.preventDefault();
                const dimId = btn.dataset.dim;
                this.openRuler(dimId);
            });
        });

        // Cancel button
        document.getElementById('ruler-cancel').addEventListener('click', () => this.closeRuler());

        // Apply button
        document.getElementById('ruler-apply').addEventListener('click', () => this.applyFraction());

        // Close on backdrop click
        document.getElementById('ruler-modal').addEventListener('click', (e) => {
            if (e.target.id === 'ruler-modal') this.closeRuler();
        });

        // Build ruler ticks
        this.buildRuler();

        // Mouse/touch events for dragging
        const container = document.getElementById('ruler-container');
        container.addEventListener('mousedown', (e) => this.startDrag(e));
        container.addEventListener('mousemove', (e) => this.drag(e));
        container.addEventListener('mouseup', () => this.endDrag());
        container.addEventListener('mouseleave', () => this.endDrag());

        container.addEventListener('touchstart', (e) => {
            e.preventDefault();
            this.startDrag(e.touches[0]);
        }, { passive: false });
        container.addEventListener('touchmove', (e) => {
            e.preventDefault();
            this.drag(e.touches[0]);
        }, { passive: false });
        container.addEventListener('touchend', () => this.endDrag());
        container.addEventListener('touchcancel', () => this.endDrag());

        // Keyboard close
        document.addEventListener('keydown', (e) => {
            if (e.key === 'Escape') {
                const modal = document.getElementById('ruler-modal');
                if (modal.style.display === 'flex') this.closeRuler();
            }
        });
    },

    buildRuler() {
        const scroll = document.getElementById('ruler-scroll');
        if (!scroll) return;

        scroll.innerHTML = '';
        const totalInches = 1;
        const totalPx = totalInches * this.pixelsPerInch;
        scroll.style.width = totalPx + 'px';

        // Tick heights (like a real ruler: inch > half > quarter > eighth > sixteenth)
        const tickHeights = {
            0: 28,    // 0" / 1" — longest (full inch marks)
            8: 22,    // 1/2" — second longest
            4: 17,    // 1/4"
            12: 17,   // 3/4"
            2: 13,    // 1/8"
            6: 13,    // 3/8"
            10: 13,   // 5/8"
            14: 13,   // 7/8"
            1: 10,    // 1/16" — shortest
            3: 10,    // 3/16"
            5: 10,    // 5/16"
            7: 10,    // 7/16"
            9: 10,    // 9/16"
            11: 10,   // 11/16"
            13: 10,   // 13/16"
            15: 10,   // 15/16"
        };

        // Draw ticks every 1/16 inch
        for (let i = 0; i <= totalInches * 16; i++) {
            const sixteenths = i % 16;
            const inch = Math.floor(i / 16);
            const px = i * this.pixelsPerInch / 16;

            // Tick line — branches upward from the baseline
            const tickLine = document.createElement('div');
            tickLine.style.position = 'absolute';
            tickLine.style.bottom = '18px';   // sit on the baseline
            tickLine.style.left = (px - 1) + 'px';
            tickLine.style.width = '2px';
            tickLine.style.height = (tickHeights[sixteenths] || 10) + 'px';
            tickLine.style.background = '#374151';
            scroll.appendChild(tickLine);


        }

        this.setScrollPosition(0);
    },

    setScrollPosition(inches) {
        const scroll = document.getElementById('ruler-scroll');
        if (!scroll) return;
        const container = document.getElementById('ruler-container');
        if (!container) return;
        const containerWidth = container.clientWidth;
        const rulerPx = inches * this.pixelsPerInch;
        const center = containerWidth / 2;
        scroll.style.transform = `translateX(${center - rulerPx}px)`;
    },

    updateDisplay(whole, frac) {
        const display = document.getElementById('ruler-display');
        if (!display) return;
        if (frac === 0 || frac === undefined) {
            display.textContent = (whole || 0) + '"';
        } else {
            display.textContent = (whole || 0) + '-' + FractionUtil.formatFraction(frac) + '"';
        }
    },

    openRuler(dimId) {
        this.activeInput = dimId;
        const modal = document.getElementById('ruler-modal');
        if (!modal) return;

        const input = document.getElementById(dimId);
        if (input) {
            const currentVal = Utils.parseDimension(input.value);
            this.wholeNumber = Math.floor(currentVal);
            const fracPart = currentVal - this.wholeNumber;
            const snappedFrac = Math.max(0, Math.min(1, Math.round(fracPart * 16) / 16));
            this.setScrollPosition(snappedFrac);
            this.updateDisplay(this.wholeNumber, snappedFrac);
        }

        modal.style.display = 'flex';
    },

    closeRuler() {
        this.activeInput = null;
        this.wholeNumber = 0;
        this.currentFrac = 0;
        const modal = document.getElementById('ruler-modal');
        if (modal) modal.style.display = 'none';
    },

    applyFraction() {
        if (!this.activeInput) return;

        const input = document.getElementById(this.activeInput);
        if (input) {
            // Combine the stored whole number with the selected fraction
            const decimal = this.wholeNumber + this.currentFrac;
            const formatted = this.wholeNumber === 0
                ? FractionUtil.formatFraction(this.currentFrac)
                : FractionUtil.formatFraction(decimal);
            input.value = formatted;
            input.dispatchEvent(new Event('input'));
        }

        this.closeRuler();
    },

    startDrag(e) {
        this.isDragging = true;
        this.startX = e.clientX;
        const scroll = document.getElementById('ruler-scroll');
        if (scroll) {
            const t = scroll.style.transform;
            const m = t.match(/translateX\(([-\d.]+)px\)/);
            this.startScroll = m ? parseFloat(m[1]) : 0;
        }
    },

    drag(e) {
        if (!this.isDragging) return;
        const dx = this.startX - e.clientX;
        const scroll = document.getElementById('ruler-scroll');
        if (!scroll) return;

        const t = scroll.style.transform;
        const m = t.match(/translateX\(([-\d.]+)px\)/);
        const current = m ? parseFloat(m[1]) : 0;
        scroll.style.transform = `translateX(${current + dx}px)`;

        const container = document.getElementById('ruler-container');
        if (container) {
            const center = container.clientWidth / 2;
            const rulerPx = center - (current + dx);
            const fraction = rulerPx / this.pixelsPerInch;
            const snapped = Math.max(0, Math.min(1, Math.round(fraction * 16) / 16));
            this.currentFrac = snapped;
            this.updateDisplay(this.wholeNumber, snapped);
        }

        this.startX = e.clientX;
    },

    endDrag() {
        if (!this.isDragging) return;
        this.isDragging = false;
        const scroll = document.getElementById('ruler-scroll');
        const container = document.getElementById('ruler-container');
        if (!scroll || !container) return;

        const t = scroll.style.transform;
        const m = t.match(/translateX\(([-\d.]+)px\)/);
        const current = m ? parseFloat(m[1]) : 0;
        const center = container.clientWidth / 2;
        const rulerPx = center - current;
        const fraction = rulerPx / this.pixelsPerInch;
        const snapped = Math.max(0, Math.min(1, Math.round(fraction * 16) / 16));

        this.currentFrac = snapped;
        this.setScrollPosition(snapped);
        this.updateDisplay(this.wholeNumber, snapped);
    }
};

// ===== APP INITIALIZATION =====
const App = {
    init() {
        console.log('Initializing HVAC Cutlist Generator...');
        
        // Load saved data
        Utils.loadFromLocalStorage();
        console.log(`Loaded ${AppState.cutlist.length} items from storage`);
        
        // Check if there's an active project and try to restore it
        const activeProjectId = ProjectManager.getActiveProjectId();
        if (activeProjectId) {
            const projectData = ProjectManager.loadProject(activeProjectId);
            if (projectData) {
                console.log(`Restoring active project: ${projectData.title}`);
                ProjectUI.loadProjectIntoApp(projectData);
            }
        }
        
        // Initialize Three.js 3D preview
        setTimeout(() => {
            const previewContainer = document.getElementById('preview-3d');
            if (previewContainer) {
                ThreePreview.init(previewContainer);
            }
        }, 200);
        
        // Set initial screen
        UI.showScreen('input');
        
        // Initialize fields
        UI.updateFields();
        
        // Set up event listeners
        Events.init();
        
        // Initialize fraction ruler
        FractionRuler.init();
        
        // Hide loading screen
        const loading = document.getElementById('app-loading');
        if (loading) {
            setTimeout(() => loading.remove(), 1000);
        }

        // Auto-save on page close when project is active
        window.addEventListener('beforeunload', () => {
            if (AppState.currentProject.id) {
                const projectData = { ...AppState.currentProject };
                projectData.cutlist = AppState.cutlist;
                projectData.currentDuct = { ...AppState.currentDuct };
                projectData.updatedAt = new Date().toISOString();
                ProjectManager.saveProject(projectData);
            }
        });
        
        console.log('✅ HVAC Cutlist Generator initialized successfully');
    }
};

// ===== PRINT PREVIEW =====
const PrintPreview = {
    // Current sort/filter/scale state
    sortBy: 'chronological',
    sortDir: 'asc',
    filterBy: 'none',
    filterValue: 'all',
    scale: 0.3,

    // Get a sorted, filtered copy of the cutlist
    getPreviewItems() {
        let items = [...AppState.cutlist];

        // Apply sort
        if (this.sortBy === 'chronological') {
            // Keep original order (add order)
        } else if (this.sortBy === 'type') {
            items.sort((a, b) => {
                const cmp = (a.typeName || '').localeCompare(b.typeName || '');
                return this.sortDir === 'asc' ? cmp : -cmp;
            });
        } else if (this.sortBy === 'width') {
            items.sort((a, b) => {
                const wa = (a.dimensionsObj && a.dimensionsObj.W) || 0;
                const wb = (b.dimensionsObj && b.dimensionsObj.W) || 0;
                return this.sortDir === 'asc' ? wa - wb : wb - wa;
            });
        } else if (this.sortBy === 'height') {
            items.sort((a, b) => {
                const ha = (a.dimensionsObj && a.dimensionsObj.H) || 0;
                const hb = (b.dimensionsObj && b.dimensionsObj.H) || 0;
                return this.sortDir === 'asc' ? ha - hb : hb - ha;
            });
        } else if (this.sortBy === 'length') {
            items.sort((a, b) => {
                const la = (a.dimensionsObj && a.dimensionsObj.L) || 0;
                const lb = (b.dimensionsObj && b.dimensionsObj.L) || 0;
                return this.sortDir === 'asc' ? la - lb : lb - la;
            });
        }

        // Apply filter
        if (this.filterBy !== 'none' && this.filterValue !== 'all') {
            items = items.filter(item => {
                if (this.filterBy === 'type') {
                    return (item.typeName || '') === this.filterValue;
                } else if (this.filterBy === 'width') {
                    return Math.round((item.dimensionsObj && item.dimensionsObj.W) || 0) === parseInt(this.filterValue);
                } else if (this.filterBy === 'height') {
                    return Math.round((item.dimensionsObj && item.dimensionsObj.H) || 0) === parseInt(this.filterValue);
                } else if (this.filterBy === 'length') {
                    return Math.round((item.dimensionsObj && item.dimensionsObj.L) || 0) === parseInt(this.filterValue);
                }
                return true;
            });
        }

        return items;
    },

    // Get unique filter values for the current filter type
    getFilterValues() {
        const filterBy = this.filterBy;
        if (filterBy === 'none' || this.filterValue === 'all') return [];

        const values = new Set();
        AppState.cutlist.forEach(item => {
            if (filterBy === 'type') {
                values.add(item.typeName);
            } else if (filterBy === 'width') {
                const w = Math.round((item.dimensionsObj && item.dimensionsObj.W) || 0);
                values.add(w.toString());
            } else if (filterBy === 'height') {
                const h = Math.round((item.dimensionsObj && item.dimensionsObj.H) || 0);
                values.add(h.toString());
            } else if (filterBy === 'length') {
                const l = Math.round((item.dimensionsObj && item.dimensionsObj.L) || 0);
                values.add(l.toString());
            }
        });

        return Array.from(values).sort((a, b) => parseInt(a) - parseInt(b) || a.localeCompare(b));
    },

    // Update the filter value dropdown options
    updateFilterDropdown() {
        const filterValueSelect = document.getElementById('print-filter-value');
        if (!filterValueSelect) return;

        const values = this.getFilterValues();
        const currentVal = this.filterValue;

        filterValueSelect.innerHTML = '<option value="all">All</option>';
        values.forEach(v => {
            const opt = document.createElement('option');
            opt.value = v;
            // Format the display text based on filter type
            let labelText = v;
            if (this.filterBy === 'type') {
                labelText = v;
            } else if (this.filterBy === 'width') {
                labelText = `${v}" W`;
            } else if (this.filterBy === 'height') {
                labelText = `${v}" H`;
            } else if (this.filterBy === 'length') {
                labelText = `${v}" L`;
            }
            opt.textContent = labelText;
            if (v === currentVal) opt.selected = true;
            filterValueSelect.appendChild(opt);
        });

        // If current value is no longer valid, reset to first available
        if (values.length > 0 && !values.includes(currentVal)) {
            this.filterValue = values[0];
            filterValueSelect.value = values[0];
        }
    },

    // Render the preview content
    render() {
        const items = this.getPreviewItems();
        const container = document.getElementById('print-cutlist-items');
        const emptyState = document.getElementById('print-empty-state');

        // Update item count
        const countEl = document.getElementById('print-item-count');
        if (countEl) {
            countEl.textContent = `${items.length} of ${AppState.cutlist.length} items`;
        }

        if (items.length === 0) {
            container.innerHTML = '';
            emptyState.style.display = 'block';
            return;
        }

        emptyState.style.display = 'none';

        // Build project info
        const projectInfo = document.getElementById('print-preview-project-info');
        if (projectInfo && AppState.currentProject.id) {
            projectInfo.textContent = `${AppState.currentProject.title} • Job #${AppState.currentProject.jobNumber || '—'} • ${AppState.currentProject.material}`;
        } else if (projectInfo) {
            projectInfo.textContent = '';
        }

        // Build date
        const dateEl = document.getElementById('print-preview-date');
        if (dateEl) {
            dateEl.textContent = `Generated: ${new Date().toLocaleDateString('en-US', { weekday: 'long', year: 'numeric', month: 'long', day: 'numeric', hour: '2-digit', minute: '2-digit' })}`;
        }

        // Update title based on active filters/sorts
        const titleEl = document.getElementById('print-preview-title');
        if (titleEl) {
            const activeParts = [];
            if (this.sortBy !== 'chronological') {
                activeParts.push(`${this.sortBy.charAt(0).toUpperCase() + this.sortBy.slice(1)} ${this.sortDir === 'asc' ? '↑' : '↓'}`);
            }
            if (this.filterBy !== 'none' && this.filterValue !== 'all') {
                let filterLabel = this.filterValue;
                if (this.filterBy === 'width') filterLabel = `${this.filterValue}" W`;
                else if (this.filterBy === 'height') filterLabel = `${this.filterValue}" H`;
                else if (this.filterBy === 'length') filterLabel = `${this.filterValue}" L`;
                else if (this.filterBy === 'type') filterLabel = this.filterValue;
                activeParts.push(`${this.filterBy}: ${filterLabel}`);
            }
            titleEl.textContent = activeParts.length ? `Print Preview — ${activeParts.join(' • ')}` : 'Print Preview';
        }

        // Helper: format side connection with optional flange size
        function formatSide(side, flangeSize) {
            if (!side || side === 'none') return 'None';
            // Flange-Out: show size first then name (e.g., 1" Flange Out)
            if (side === 'flange') {
                return FractionUtil.formatFraction(flangeSize) + '" Flange Out';
            }
            // Flange-In: show size first then name (e.g., 1" Flange In)
            if (side === 'flange-in') {
                return FractionUtil.formatFraction(flangeSize) + '" Flange In';
            }
            // Proper capitalization for S&D and D&S
            return side === 'sd' ? 'S&D' : side === 'ds' ? 'D&S' : side.charAt(0).toUpperCase() + side.slice(1);
        }

        // Build cutlist items
        const html = items.map((item, index) => {
            const sideA = formatSide(item.sideA, item.flangeSizeA);
            const sideB = formatSide(item.sideB, item.flangeSizeB);
            const hasA = item.sideA && item.sideA !== 'none';
            const hasB = item.sideB && item.sideB !== 'none';

            // Build connection display: fraction style if both sides have connections
            let connectionHTML = '';
            if (hasA && hasB) {
                connectionHTML = `<span style="display:inline-block; margin:0 4px; padding:2px 8px; border-radius:4px; line-height:1.3; background:#d1fae5 !important; color:#065f46 !important; width:auto; white-space:nowrap;"><span class="conn-top" style="display:block; font-weight:600; font-size:10px; text-align:center; background:transparent !important; padding:0 !important; border-radius:0 !important;">${sideA}</span><span class="conn-line" style="display:block; width:100%; height:1px; background:#065f46 !important; margin:2px 0;"></span><span class="conn-bottom" style="display:block; font-weight:600; font-size:10px; text-align:center; background:transparent !important; padding:0 !important; border-radius:0 !important;">${sideB}</span></span>`;
            } else if (hasA) {
                connectionHTML = `<span class="connection">A: ${sideA}</span>`;
            } else if (hasB) {
                connectionHTML = `<span class="connection">B: ${sideB}</span>`;
            }

            return `<div class="cutlist-item" data-id="${item.id}">
                <div class="cutlist-item-header">
                    <div>
                        <span class="cutlist-item-type">${item.typeName}</span>
                        ${item.label ? `<span class="cutlist-item-label">"${item.label}"</span>` : ''}
                    </div>
                    <span style="color:#9ca3af; font-size:13px;">#${index + 1}</span>
                </div>
                <div class="cutlist-item-details">
                    <span class="quantity" style="flex: 0 0 auto !important;">Qty: ${item.quantity}</span>
                    <span class="dimensions" style="flex: 0 0 auto !important; min-width: 0 !important; max-width: none !important;">${item.dimensions}</span>
                    ${connectionHTML}
                    ${item.notes ? `<span class="notes">${item.notes}</span>` : ''}
                </div>
            </div>`;
        }).join('');

        container.innerHTML = html;

        // Apply scale to the cutlist items container
        const itemsContainer = document.getElementById('print-cutlist-items');
        if (itemsContainer) {
            itemsContainer.style.transform = `scale(${this.scale})`;
            itemsContainer.style.transformOrigin = 'top center';
            itemsContainer.style.width = `${100 / this.scale}%`;
            itemsContainer.style.maxWidth = '100%';
            itemsContainer.style.overflow = 'hidden';
        }
    },

    open() {
        const modal = document.getElementById('print-preview-modal');
        if (!modal) {
            console.error('Print preview modal element not found!');
            return;
        }
        console.log('Opening print preview, cutlist length:', AppState.cutlist.length);

        // Reset to defaults
        this.sortBy = 'chronological';
        this.sortDir = 'asc';
        this.filterBy = 'none';
        this.filterValue = 'all';
        this.scale = 0.3;

        // Update dropdowns to defaults
        const sortBySelect = document.getElementById('print-sort-by');
        const sortDirSelect = document.getElementById('print-sort-dir');
        const filterBySelect = document.getElementById('print-filter-by');
        const scaleSelect = document.getElementById('print-scale');
        if (sortBySelect) sortBySelect.value = 'chronological';
        if (sortDirSelect) sortDirSelect.value = 'asc';
        if (filterBySelect) filterBySelect.value = 'none';
        if (scaleSelect) scaleSelect.value = this.scale.toString();

        this.updateFilterDropdown();
        this.render();

        modal.style.display = 'flex';
        console.log('Modal display set to flex');
    },

    close() {
        const modal = document.getElementById('print-preview-modal');
        if (modal) modal.style.display = 'none';
    },

    print() {
        console.log('Print button clicked, triggering window.print()');
        // Temporarily hide the modal elements for clean print
        const modal = document.getElementById('print-preview-modal');
        if (modal) {
            // Ensure the modal is visible for print
            modal.style.display = 'block';
        }
        window.print();
    }
};

// Make functions globally accessible for inline onclick handlers
window.PrintPreview = PrintPreview;
window.UI = UI;
window.ThreePreview = ThreePreview;
window.AppState = AppState;
window.ProjectUI = ProjectUI;

// Start app when DOM is ready
document.addEventListener('DOMContentLoaded', () => {
    App.init();
});
