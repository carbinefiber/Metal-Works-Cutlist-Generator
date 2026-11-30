/**
 * Tests for Core Utility Functions
 * These are pure functions extracted from app.js for testing
 */

// Pure utility functions (extracted from app.js)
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
    },
    
    validateDuct(typeId, dimensions) {
        switch (typeId) {
            case 'rectangular':
                return dimensions.H >= 4 && dimensions.H <= 72 &&
                       dimensions.W >= 4 && dimensions.W <= 72 &&
                       dimensions.L >= 1 && dimensions.L <= 240 &&
                       dimensions.H > 0 && dimensions.W > 0 && dimensions.L > 0;
            case 'round':
                return dimensions.D >= 4 && dimensions.D <= 60 &&
                       dimensions.L >= 1 && dimensions.L <= 240 &&
                       dimensions.D > 0 && dimensions.L > 0;
            case 'square':
                return dimensions.W >= 4 && dimensions.W <= 72 &&
                       dimensions.L >= 1 && dimensions.L <= 240 &&
                       dimensions.W > 0 && dimensions.L > 0;
            case 'transition':
                return dimensions.H1 > 0 && dimensions.W1 > 0 && dimensions.H2 > 0 && dimensions.W2 > 0 && dimensions.L > 0;
            case 'elbow':
                return dimensions.D > 0 && dimensions.R > 0 && dimensions.A > 0;
            case 'tee':
                return dimensions.D > 0 && dimensions.D2 > 0 && dimensions.L > 0;
            default:
                return false;
        }
    }
};

// Mock localStorage for testing
const createMockStorage = () => {
    const storage = {};
    return {
        getItem: (key) => storage[key] || null,
        setItem: (key, value) => { storage[key] = String(value); },
        removeItem: (key) => { delete storage[key]; },
        clear: () => { Object.keys(storage).forEach(key => delete storage[key]); }
    };
};

const AppState = {
    cutlist: []
};

const UtilsCore = {
    saveToLocalStorage(storage, cutlist) {
        try {
            storage.setItem('hvac_cutlist', JSON.stringify(cutlist));
            storage.setItem('hvac_cutlist_count', cutlist.length.toString());
        } catch (e) {
            console.warn('localStorage save failed:', e);
        }
    },
    
    loadFromLocalStorage(storage, cutlist) {
        try {
            const saved = storage.getItem('hvac_cutlist');
            if (saved) {
                const parsed = JSON.parse(saved);
                if (Array.isArray(parsed) && parsed.length > 0) {
                    cutlist.length = 0;
                    cutlist.push(...parsed);
                }
            }
        } catch (e) {
            console.warn('localStorage load failed:', e);
            cutlist.length = 0;
        }
    }
};

describe('Utils Core Functions', () => {
    describe('generateId', () => {
        test('should generate a unique ID string', () => {
            const id1 = Utils.generateId();
            const id2 = Utils.generateId();
            expect(typeof id1).toBe('string');
            expect(typeof id2).toBe('string');
            expect(id1).not.toBe(id2);
        });

        test('should generate ID with consistent prefix', () => {
            const id = Utils.generateId();
            expect(id.startsWith('d')).toBe(true);
        });

        test('should generate unique IDs in quick succession', () => {
            const ids = new Set();
            for (let i = 0; i < 20; i++) {
                ids.add(Utils.generateId());
            }
            expect(ids.size).toBe(20);
        });
    });

    describe('formatDimensions', () => {
        test('should format rectangular dimensions correctly', () => {
            const result = Utils.formatDimensions({ H: 12, W: 6, L: 40 }, 'rectangular');
            expect(result).toBe('12"×6"×40"');
        });

        test('should format round dimensions correctly', () => {
            const result = Utils.formatDimensions({ D: 10, L: 36 }, 'round');
            expect(result).toBe('Ø10"×36"');
        });

        test('should format square dimensions correctly', () => {
            const result = Utils.formatDimensions({ W: 12, L: 48 }, 'square');
            expect(result).toBe('12"×12"×48"');
        });

        test('should format transition dimensions correctly', () => {
            const result = Utils.formatDimensions({ H1: 24, W1: 12, H2: 12, W2: 6, L: 24 }, 'transition');
            expect(result).toBe('24×12→12×6×24"');
        });

        test('should format elbow dimensions correctly', () => {
            const result = Utils.formatDimensions({ D: 10, R: 15, A: 90 }, 'elbow');
            expect(result).toBe('Ø10" R=15" 90°');
        });

        test('should format tee dimensions correctly', () => {
            const result = Utils.formatDimensions({ D: 10, D2: 6, L: 24 }, 'tee');
            expect(result).toBe('Ø10"÷Ø6"×24"');
        });

        test('should return empty string for unknown type', () => {
            const result = Utils.formatDimensions({ W: 12, L: 40 }, 'unknown');
            expect(result).toBe('');
        });
    });

    describe('validateDuct', () => {
        describe('rectangular duct validation', () => {
            test('should accept valid rectangular dimensions', () => {
                expect(Utils.validateDuct('rectangular', { H: 12, W: 6, L: 40 })).toBe(true);
            });

            test('should reject H below minimum (4)', () => {
                expect(Utils.validateDuct('rectangular', { H: 3, W: 6, L: 40 })).toBe(false);
            });

            test('should reject H above maximum (72)', () => {
                expect(Utils.validateDuct('rectangular', { H: 73, W: 6, L: 40 })).toBe(false);
            });

            test('should reject W below minimum (4)', () => {
                expect(Utils.validateDuct('rectangular', { H: 12, W: 3, L: 40 })).toBe(false);
            });

            test('should reject W above maximum (72)', () => {
                expect(Utils.validateDuct('rectangular', { H: 12, W: 73, L: 40 })).toBe(false);
            });

            test('should reject L below minimum (1)', () => {
                expect(Utils.validateDuct('rectangular', { H: 12, W: 6, L: 0 })).toBe(false);
            });

            test('should reject L above maximum (240)', () => {
                expect(Utils.validateDuct('rectangular', { H: 12, W: 6, L: 241 })).toBe(false);
            });

            test('should reject zero or negative H', () => {
                expect(Utils.validateDuct('rectangular', { H: 0, W: 6, L: 40 })).toBe(false);
                expect(Utils.validateDuct('rectangular', { H: -5, W: 6, L: 40 })).toBe(false);
            });
        });

        describe('round duct validation', () => {
            test('should accept valid round dimensions', () => {
                expect(Utils.validateDuct('round', { D: 10, L: 36 })).toBe(true);
            });

            test('should reject D below minimum (4)', () => {
                expect(Utils.validateDuct('round', { D: 3, L: 36 })).toBe(false);
            });

            test('should reject D above maximum (60)', () => {
                expect(Utils.validateDuct('round', { D: 61, L: 36 })).toBe(false);
            });

            test('should reject L below minimum (1)', () => {
                expect(Utils.validateDuct('round', { D: 10, L: 0 })).toBe(false);
            });

            test('should reject L above maximum (240)', () => {
                expect(Utils.validateDuct('round', { D: 10, L: 241 })).toBe(false);
            });

            test('should reject zero diameter', () => {
                expect(Utils.validateDuct('round', { D: 0, L: 36 })).toBe(false);
            });
        });

        describe('square duct validation', () => {
            test('should accept valid square dimensions', () => {
                expect(Utils.validateDuct('square', { W: 12, L: 48 })).toBe(true);
            });

            test('should reject W below minimum (4)', () => {
                expect(Utils.validateDuct('square', { W: 3, L: 48 })).toBe(false);
            });

            test('should reject W above maximum (72)', () => {
                expect(Utils.validateDuct('square', { W: 73, L: 48 })).toBe(false);
            });

            test('should reject L below minimum (1)', () => {
                expect(Utils.validateDuct('square', { W: 12, L: 0 })).toBe(false);
            });

            test('should reject L above maximum (240)', () => {
                expect(Utils.validateDuct('square', { W: 12, L: 241 })).toBe(false);
            });
        });

        describe('transition duct validation', () => {
            test('should accept valid transition dimensions', () => {
                expect(Utils.validateDuct('transition', { H1: 24, W1: 12, H2: 12, W2: 6, L: 24 })).toBe(true);
            });

            test('should reject zero or negative dimensions', () => {
                expect(Utils.validateDuct('transition', { H1: 0, W1: 12, H2: 12, W2: 6, L: 24 })).toBe(false);
                expect(Utils.validateDuct('transition', { H1: 24, W1: -1, H2: 12, W2: 6, L: 24 })).toBe(false);
            });
        });

        describe('elbow validation', () => {
            test('should accept valid elbow dimensions', () => {
                expect(Utils.validateDuct('elbow', { D: 10, R: 15, A: 90 })).toBe(true);
            });

            test('should reject zero or negative dimensions', () => {
                expect(Utils.validateDuct('elbow', { D: 0, R: 15, A: 90 })).toBe(false);
                expect(Utils.validateDuct('elbow', { D: 10, R: 0, A: 90 })).toBe(false);
                expect(Utils.validateDuct('elbow', { D: 10, R: 15, A: 0 })).toBe(false);
            });
        });

        describe('tee validation', () => {
            test('should accept valid tee dimensions', () => {
                expect(Utils.validateDuct('tee', { D: 10, D2: 6, L: 24 })).toBe(true);
            });

            test('should reject zero or negative dimensions', () => {
                expect(Utils.validateDuct('tee', { D: 0, D2: 6, L: 24 })).toBe(false);
                expect(Utils.validateDuct('tee', { D: 10, D2: 0, L: 24 })).toBe(false);
                expect(Utils.validateDuct('tee', { D: 10, D2: 6, L: 0 })).toBe(false);
            });
        });

        describe('unknown duct type', () => {
            test('should return false for unknown type', () => {
                expect(Utils.validateDuct('unknown', { H: 12, W: 6, L: 40 })).toBe(false);
            });
        });
    });

    describe('saveToLocalStorage and loadFromLocalStorage', () => {
        test('should save cutlist to storage', () => {
            const storage = createMockStorage();
            const cutlist = [{ id: 'test1', typeName: 'Rectangular Duct', dimensions: '12"×6"×40"' }];
            UtilsCore.saveToLocalStorage(storage, cutlist);
            
            expect(storage.getItem('hvac_cutlist')).toBeDefined();
            expect(JSON.parse(storage.getItem('hvac_cutlist'))).toHaveLength(1);
        });

        test('should save cutlist count to storage', () => {
            const storage = createMockStorage();
            const cutlist = [{ id: 'test1' }, { id: 'test2' }, { id: 'test3' }];
            UtilsCore.saveToLocalStorage(storage, cutlist);
            
            expect(storage.getItem('hvac_cutlist_count')).toBe('3');
        });

        test('should load cutlist from storage', () => {
            const storage = createMockStorage();
            const cutlist = [];
            storage.setItem('hvac_cutlist', JSON.stringify([
                { id: 'loaded1', typeName: 'Test' },
                { id: 'loaded2', typeName: 'Test2' }
            ]));
            UtilsCore.loadFromLocalStorage(storage, cutlist);
            
            expect(cutlist).toHaveLength(2);
            expect(cutlist[0].id).toBe('loaded1');
        });

        test('should not modify cutlist if no saved data', () => {
            const storage = createMockStorage();
            const cutlist = [{ id: 'original' }];
            UtilsCore.loadFromLocalStorage(storage, cutlist);
            
            expect(cutlist).toHaveLength(1);
            expect(cutlist[0].id).toBe('original');
        });

        test('should reset to empty array if corrupted data', () => {
            const storage = createMockStorage();
            const cutlist = [{ id: 'original' }];
            storage.setItem('hvac_cutlist', 'not valid json');
            UtilsCore.loadFromLocalStorage(storage, cutlist);
            
            expect(cutlist).toEqual([]);
        });

        test('should ignore non-array saved data', () => {
            const storage = createMockStorage();
            const cutlist = [];
            storage.setItem('hvac_cutlist', JSON.stringify({ not: 'array' }));
            UtilsCore.loadFromLocalStorage(storage, cutlist);
            
            expect(cutlist).toEqual([]);
        });

        test('should ignore empty array saved data', () => {
            const storage = createMockStorage();
            const cutlist = [{ id: 'original' }];
            storage.setItem('hvac_cutlist', JSON.stringify([]));
            UtilsCore.loadFromLocalStorage(storage, cutlist);
            
            expect(cutlist).toHaveLength(1);
        });
    });
});
