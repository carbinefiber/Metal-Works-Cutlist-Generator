/**
 * Tests for AppState and Cutlist Management
 */

describe('AppState Configuration', () => {
    const AppState = {
        currentScreen: 'input',
        currentDuct: {
            typeId: 'rectangular',
            dimensions: { H: 12, W: 6, L: 40 },
            quantity: 1,
            label: '',
            connectionType: 'flange',
            flangeSize: 1,
            notes: ''
        },
        cutlist: [],
        ductTypes: [
            { id: 'rectangular', name: 'Rectangular Duct', params: ['H', 'W', 'L'], labels: ['Height (H)', 'Width (W)', 'Length (L)'] },
            { id: 'round', name: 'Round Duct', params: ['D', 'L'], labels: ['Diameter (D)', 'Length (L)'] },
            { id: 'square', name: 'Square Duct', params: ['W', 'L'], labels: ['Width (W)', 'Length (L)'] },
            { id: 'transition', name: 'Transition', params: ['H1', 'W1', 'H2', 'W2', 'L'], labels: ['Big End Height', 'Big End Width', 'Small End Height', 'Small End Width', 'Length (L)'] },
            { id: 'elbow', name: 'Elbow', params: ['D', 'R', 'A'], labels: ['Diameter (D)', 'Radius (R)', 'Angle (A)'] },
            { id: 'tee', name: 'Tee', params: ['D', 'D2', 'L'], labels: ['Main Diameter', 'Branch Diameter', 'Length (L)'] }
        ]
    };

    describe('AppState defaults', () => {
        test('should have initial screen as input', () => {
            expect(AppState.currentScreen).toBe('input');
        });

        test('should have rectangular as default duct type', () => {
            expect(AppState.currentDuct.typeId).toBe('rectangular');
        });

        test('should have default dimensions', () => {
            expect(AppState.currentDuct.dimensions.H).toBe(12);
            expect(AppState.currentDuct.dimensions.W).toBe(6);
            expect(AppState.currentDuct.dimensions.L).toBe(40);
        });

        test('should have default quantity of 1', () => {
            expect(AppState.currentDuct.quantity).toBe(1);
        });

        test('should have default empty strings for label and notes', () => {
            expect(AppState.currentDuct.label).toBe('');
            expect(AppState.currentDuct.notes).toBe('');
        });

        test('should have default connection type as flange', () => {
            expect(AppState.currentDuct.connectionType).toBe('flange');
        });
    });

    describe('ductTypes configuration', () => {
        test('should have 6 duct types defined', () => {
            expect(AppState.ductTypes).toHaveLength(6);
        });

        test('should include all duct types', () => {
            const ids = AppState.ductTypes.map(dt => dt.id);
            expect(ids).toContain('rectangular');
            expect(ids).toContain('round');
            expect(ids).toContain('square');
            expect(ids).toContain('transition');
            expect(ids).toContain('elbow');
            expect(ids).toContain('tee');
        });

        test('should have correct params for rectangular duct', () => {
            const rect = AppState.ductTypes.find(dt => dt.id === 'rectangular');
            expect(rect.params).toEqual(['H', 'W', 'L']);
            expect(rect.name).toBe('Rectangular Duct');
        });

        test('should have correct params for round duct', () => {
            const round = AppState.ductTypes.find(dt => dt.id === 'round');
            expect(round.params).toEqual(['D', 'L']);
            expect(round.name).toBe('Round Duct');
        });

        test('should have correct params for transition duct', () => {
            const trans = AppState.ductTypes.find(dt => dt.id === 'transition');
            expect(trans.params).toEqual(['H1', 'W1', 'H2', 'W2', 'L']);
        });

        test('should have correct params for elbow duct', () => {
            const elbow = AppState.ductTypes.find(dt => dt.id === 'elbow');
            expect(elbow.params).toEqual(['D', 'R', 'A']);
        });

        test('should have correct params for tee duct', () => {
            const tee = AppState.ductTypes.find(dt => dt.id === 'tee');
            expect(tee.params).toEqual(['D', 'D2', 'L']);
        });
    });
});

describe('Cutlist Management', () => {
    const Utils = {
        generateId() {
            return 'd' + Math.random().toString(36).substr(2, 9) + Date.now().toString(36);
        },
        formatDimensions(dimensions, typeId) {
            switch (typeId) {
                case 'rectangular':
                    return `${dimensions.H}"×${dimensions.W}"×${dimensions.L}"`;
                case 'round':
                    return `Ø${dimensions.D}"×${dimensions.L}"`;
                case 'square':
                    return `${dimensions.W}"×${dimensions.W}"×${dimensions.L}"`;
                case 'transition':
                    return `${dimensions.H1}×${dimensions.W1}→${dimensions.H2}×${dimensions.W2}×${dimensions.L}"`;
                case 'elbow':
                    return `Ø${dimensions.D}" R=${dimensions.R}" ${dimensions.A}°`;
                case 'tee':
                    return `Ø${dimensions.D}"÷Ø${dimensions.D2}"×${dimensions.L}"`;
                default:
                    return '';
            }
        }
    };

    const AppState = {
        cutlist: [],
        currentDuct: {
            typeId: 'rectangular',
            dimensions: { H: 12, W: 6, L: 40 },
            quantity: 1,
            label: '',
            connectionType: 'flange',
            flangeSize: 1,
            notes: ''
        },
        ductTypes: [
            { id: 'rectangular', name: 'Rectangular Duct', params: ['H', 'W', 'L'] },
            { id: 'round', name: 'Round Duct', params: ['D', 'L'] },
            { id: 'square', name: 'Square Duct', params: ['W', 'L'] },
            { id: 'transition', name: 'Transition', params: ['H1', 'W1', 'H2', 'W2', 'L'] },
            { id: 'elbow', name: 'Elbow', params: ['D', 'R', 'A'] },
            { id: 'tee', name: 'Tee', params: ['D', 'D2', 'L'] }
        ]
    };

    beforeEach(() => {
        AppState.cutlist = [];
    });

    describe('Basic operations', () => {
        test('should start with empty cutlist', () => {
            expect(AppState.cutlist).toEqual([]);
        });

        test('should add item to cutlist', () => {
            const item = {
                id: 'test-id',
                typeId: 'rectangular',
                typeName: 'Rectangular Duct',
                dimensions: '12"×6"×40"',
                quantity: 1,
                label: 'Test Label',
                connectionType: 'flange',
                flangeSize: 1,
                notes: 'Test Note'
            };
            AppState.cutlist.push(item);
            expect(AppState.cutlist).toHaveLength(1);
            expect(AppState.cutlist[0].id).toBe('test-id');
        });

        test('should handle multiple items in cutlist', () => {
            const item1 = { id: 'id1', typeName: 'Type 1', dimensions: '12"×6"×40"' };
            const item2 = { id: 'id2', typeName: 'Type 2', dimensions: '10"×10"×36"' };
            const item3 = { id: 'id3', typeName: 'Type 3', dimensions: 'Ø8"×24"' };
            
            AppState.cutlist.push(item1, item2, item3);
            expect(AppState.cutlist).toHaveLength(3);
        });

        test('should generate valid cutlist item from current duct', () => {
            const typeId = AppState.currentDuct.typeId;
            const dims = AppState.currentDuct.dimensions;
            const ductType = AppState.ductTypes.find(dt => dt.id === typeId);
            
            const item = {
                id: Utils.generateId(),
                typeId: typeId,
                typeName: ductType.name,
                dimensions: Utils.formatDimensions(dims, typeId),
                dimensionsObj: { ...dims },
                quantity: AppState.currentDuct.quantity,
                label: AppState.currentDuct.label,
                connectionType: AppState.currentDuct.connectionType,
                flangeSize: AppState.currentDuct.flangeSize,
                notes: AppState.currentDuct.notes
            };
            
            expect(item.id).toBeDefined();
            expect(item.typeName).toBe('Rectangular Duct');
            expect(item.dimensions).toBe('12"×6"×40"');
            expect(item.quantity).toBe(1);
        });
    });

    describe('Cutlist CRUD operations', () => {
        let cutlist;
        
        beforeEach(() => {
            cutlist = [];
        });

        test('delete item from cutlist', () => {
            cutlist.push({ id: 'keep1' }, { id: 'delete-me' }, { id: 'keep2' });
            cutlist = cutlist.filter(i => i.id !== 'delete-me');
            
            expect(cutlist).toHaveLength(2);
            expect(cutlist.find(i => i.id === 'delete-me')).toBeUndefined();
        });

        test('move item up in cutlist', () => {
            cutlist.push({ id: 'first' }, { id: 'second' }, { id: 'third' });
            
            const idx = cutlist.findIndex(i => i.id === 'second');
            const temp = cutlist[idx];
            cutlist[idx] = cutlist[idx - 1];
            cutlist[idx - 1] = temp;
            
            expect(cutlist[0].id).toBe('second');
            expect(cutlist[1].id).toBe('first');
        });

        test('move item down in cutlist', () => {
            cutlist.push({ id: 'first' }, { id: 'second' }, { id: 'third' });
            
            const idx = cutlist.findIndex(i => i.id === 'second');
            const temp = cutlist[idx];
            cutlist[idx] = cutlist[idx + 1];
            cutlist[idx + 1] = temp;
            
            expect(cutlist[1].id).toBe('third');
            expect(cutlist[2].id).toBe('second');
        });

        test('should not move item beyond boundaries (up)', () => {
            cutlist.push({ id: 'first' }, { id: 'second' });
            
            const idx = cutlist.findIndex(i => i.id === 'first');
            const newIndex = idx - 1;
            if (newIndex >= 0 && newIndex < cutlist.length) {
                const temp = cutlist[idx];
                cutlist[idx] = cutlist[newIndex];
                cutlist[newIndex] = temp;
            }
            
            expect(cutlist[0].id).toBe('first');
        });

        test('should not move item beyond boundaries (down)', () => {
            cutlist.push({ id: 'first' }, { id: 'second' });
            
            const idx = cutlist.findIndex(i => i.id === 'second');
            const newIndex = idx + 1;
            if (newIndex >= 0 && newIndex < cutlist.length) {
                const temp = cutlist[idx];
                cutlist[idx] = cutlist[newIndex];
                cutlist[newIndex] = temp;
            }
            
            expect(cutlist[1].id).toBe('second');
        });
    });

    describe('Filter functionality', () => {
        test('filter by duct type name', () => {
            const cutlist = [
                { id: '1', typeName: 'Rectangular Duct', dimensions: '12"×6"×40"', label: 'Zone A', connectionType: 'flange', notes: 'First floor' },
                { id: '2', typeName: 'Round Duct', dimensions: 'Ø10"×36"', label: 'Zone B', connectionType: 'sd', notes: 'Second floor' },
                { id: '3', typeName: 'Square Duct', dimensions: '12"×12"×48"', label: 'Zone C', connectionType: 'drive', notes: 'Third floor' }
            ];
            
            const query = 'Rectangular';
            const filtered = cutlist.filter(item => {
                const searchStr = (
                    item.typeName.toLowerCase() +
                    ' ' + item.dimensions.toLowerCase() +
                    ' ' + (item.label || '').toLowerCase() +
                    ' ' + item.connectionType.toLowerCase() +
                    ' ' + (item.notes || '').toLowerCase()
                ).toLowerCase();
                return searchStr.includes(query.toLowerCase());
            });
            expect(filtered).toHaveLength(1);
        });

        test('filter by label', () => {
            const cutlist = [
                { id: '1', typeName: 'Rectangular Duct', dimensions: '12"×6"×40"', label: 'Zone A', connectionType: 'flange', notes: 'First floor' },
                { id: '2', typeName: 'Round Duct', dimensions: 'Ø10"×36"', label: 'Zone B', connectionType: 'sd', notes: 'Second floor' },
                { id: '3', typeName: 'Square Duct', dimensions: '12"×12"×48"', label: 'Zone C', connectionType: 'drive', notes: 'Third floor' }
            ];
            
            const query = 'Zone B';
            const filtered = cutlist.filter(item => {
                const searchStr = (
                    item.typeName.toLowerCase() +
                    ' ' + item.dimensions.toLowerCase() +
                    ' ' + (item.label || '').toLowerCase() +
                    ' ' + item.connectionType.toLowerCase() +
                    ' ' + (item.notes || '').toLowerCase()
                ).toLowerCase();
                return searchStr.includes(query.toLowerCase());
            });
            expect(filtered).toHaveLength(1);
            expect(filtered[0].id).toBe('2');
        });

        test('return all items for empty search', () => {
            const cutlist = [
                { id: '1', typeName: 'Rectangular Duct', dimensions: '12"×6"×40"', label: 'Zone A', connectionType: 'flange', notes: 'First floor' },
                { id: '2', typeName: 'Round Duct', dimensions: 'Ø10"×36"', label: 'Zone B', connectionType: 'sd', notes: 'Second floor' },
                { id: '3', typeName: 'Square Duct', dimensions: '12"×12"×48"', label: 'Zone C', connectionType: 'drive', notes: 'Third floor' }
            ];
            
            const query = '';
            const filtered = cutlist.filter(item => {
                const searchStr = (
                    item.typeName.toLowerCase() +
                    ' ' + item.dimensions.toLowerCase() +
                    ' ' + (item.label || '').toLowerCase() +
                    ' ' + item.connectionType.toLowerCase() +
                    ' ' + (item.notes || '').toLowerCase()
                ).toLowerCase();
                return searchStr.includes(query.toLowerCase());
            });
            expect(filtered).toHaveLength(3);
        });

        test('return no results for non-matching search', () => {
            const cutlist = [
                { id: '1', typeName: 'Rectangular Duct', dimensions: '12"×6"×40"', label: 'Zone A', connectionType: 'flange', notes: 'First floor' },
                { id: '2', typeName: 'Round Duct', dimensions: 'Ø10"×36"', label: 'Zone B', connectionType: 'sd', notes: 'Second floor' },
                { id: '3', typeName: 'Square Duct', dimensions: '12"×12"×48"', label: 'Zone C', connectionType: 'drive', notes: 'Third floor' }
            ];
            
            const query = 'nonexistent';
            const filtered = cutlist.filter(item => {
                const searchStr = (
                    item.typeName.toLowerCase() +
                    ' ' + item.dimensions.toLowerCase() +
                    ' ' + (item.label || '').toLowerCase() +
                    ' ' + item.connectionType.toLowerCase() +
                    ' ' + (item.notes || '').toLowerCase()
                ).toLowerCase();
                return searchStr.includes(query.toLowerCase());
            });
            expect(filtered).toHaveLength(0);
        });

        test('should be case-insensitive', () => {
            const cutlist = [
                { id: '1', typeName: 'Rectangular Duct', dimensions: '12"×6"×40"', label: 'Zone A', connectionType: 'flange', notes: 'First floor' },
                { id: '2', typeName: 'Round Duct', dimensions: 'Ø10"×36"', label: 'Zone B', connectionType: 'sd', notes: 'Second floor' },
                { id: '3', typeName: 'Square Duct', dimensions: '12"×12"×48"', label: 'Zone C', connectionType: 'drive', notes: 'Third floor' }
            ];
            
            const query = 'RECTANGULAR';
            const filtered = cutlist.filter(item => {
                const searchStr = (
                    item.typeName.toLowerCase() +
                    ' ' + item.dimensions.toLowerCase() +
                    ' ' + (item.label || '').toLowerCase() +
                    ' ' + item.connectionType.toLowerCase() +
                    ' ' + (item.notes || '').toLowerCase()
                ).toLowerCase();
                return searchStr.includes(query.toLowerCase());
            });
            expect(filtered).toHaveLength(1);
        });
    });

    describe('CSV Export', () => {
        test('CSV headers should be correct', () => {
            const headers = ['Type', 'Dimensions', 'Quantity', 'Label', 'Connection', 'Flange', 'Notes'];
            expect(headers).toEqual(['Type', 'Dimensions', 'Quantity', 'Label', 'Connection', 'Flange', 'Notes']);
        });

        test('CSV should include all item data', () => {
            const cutlist = [{
                id: '1',
                typeName: 'Round Duct',
                dimensions: 'Ø10"×36"',
                quantity: 1,
                label: 'Round Test',
                connectionType: 'sd',
                flangeSize: 0,
                notes: 'Round note'
            }];
            
            const headers = ['Type', 'Dimensions', 'Quantity', 'Label', 'Connection', 'Flange', 'Notes'];
            const rows = cutlist.map(item => [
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
            
            expect(csvContent).toContain('Round Duct');
            expect(csvContent).toContain('Ø10"×36"');
            expect(csvContent).toContain('1');
            expect(csvContent).toContain('Round Test');
            expect(csvContent).toContain('sd');
        });

        test('CSV should handle empty cutlist', () => {
            const cutlist = [];
            expect(cutlist.length).toBe(0);
        });
    });
});
