/**
 * Tests for Fraction Utilities - fraction input and display
 */

// ===== FRACTION UTILITY =====
const FractionUtil = {
    parseFraction(str) {
        if (!str || str.trim() === '') return 0;
        str = str.trim();
        if (/^-?\d+(\.\d+)?$/.test(str)) {
            return parseFloat(str);
        }
        const mixedMatch = str.match(/^(\d+)\s*[-\s]\s*(\d+)\s*\/\s*(\d+)$/);
        if (mixedMatch) {
            const whole = parseInt(mixedMatch[1]);
            const num = parseInt(mixedMatch[2]);
            const den = parseInt(mixedMatch[3]);
            if (den === 0) return 0;
            return whole + num / den;
        }
        const fracMatch = str.match(/^\s*(\d+)\s*\/\s*(\d+)\s*$/);
        if (fracMatch) {
            const num = parseInt(fracMatch[1]);
            const den = parseInt(fracMatch[2]);
            if (den === 0) return 0;
            return num / den;
        }
        return parseFloat(str) || 0;
    },

    formatFraction(decimal, maxDenom = 16) {
        if (decimal === 0) return '0';
        const whole = Math.floor(decimal);
        const frac = decimal - whole;
        if (frac === 0) return whole.toString();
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
        if (best.n === 0) return whole.toString();
        if (whole === 0) return `${best.n}/${best.d}`;
        return `${whole}-${best.n}/${best.d}`;
    },

    isFractional(decimal) {
        const frac = decimal % 1;
        const rounded = Math.round(frac * 16) / 16;
        return Math.abs(frac - rounded) < 0.001 && frac > 0;
    }
};

// ===== UTILS (adapted for testing) =====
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
                return `${fmt(dimensions.H)}"×${fmt(dimensions.W)}"×${fmt(dimensions.L)}"`;
            case 'round':
                return `Ø${fmt(dimensions.D)}"×${fmt(dimensions.L)}"`;
            case 'square':
                return `${fmt(dimensions.W)}"×${fmt(dimensions.W)}"×${fmt(dimensions.L)}"`;
            case 'transition':
                return `${fmt(dimensions.H1)}×${fmt(dimensions.W1)}→${fmt(dimensions.H2)}×${fmt(dimensions.W2)}×${fmt(dimensions.L)}"`;
            case 'elbow':
                return `Ø${fmt(dimensions.D)}" R=${fmt(dimensions.R)}" ${dimensions.A}°`;
            case 'tee':
                return `Ø${fmt(dimensions.D)}"÷Ø${fmt(dimensions.D2)}"×${fmt(dimensions.L)}"`;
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

describe('Fraction Utilities', () => {
    describe('parseFraction', () => {
        test('should parse whole numbers', () => {
            expect(FractionUtil.parseFraction('12')).toBe(12);
            expect(FractionUtil.parseFraction('0')).toBe(0);
            expect(FractionUtil.parseFraction('40')).toBe(40);
        });

        test('should parse decimals', () => {
            expect(FractionUtil.parseFraction('12.5')).toBe(12.5);
            expect(FractionUtil.parseFraction('0.5')).toBe(0.5);
            expect(FractionUtil.parseFraction('1.75')).toBe(1.75);
        });

        test('should parse simple fractions', () => {
            expect(FractionUtil.parseFraction('1/2')).toBe(0.5);
            expect(FractionUtil.parseFraction('3/4')).toBe(0.75);
            expect(FractionUtil.parseFraction('5/8')).toBe(0.625);
            expect(FractionUtil.parseFraction('1/16')).toBeCloseTo(0.0625, 4);
            expect(FractionUtil.parseFraction('11/16')).toBeCloseTo(0.6875, 4);
        });

        test('should parse mixed numbers', () => {
            expect(FractionUtil.parseFraction('1-1/2')).toBe(1.5);
            expect(FractionUtil.parseFraction('12-5/8')).toBeCloseTo(12.625, 4);
            expect(FractionUtil.parseFraction('0-3/4')).toBe(0.75);
            expect(FractionUtil.parseFraction('8-7/16')).toBeCloseTo(8.4375, 4);
        });

        test('should handle empty and null', () => {
            expect(FractionUtil.parseFraction('')).toBe(0);
            expect(FractionUtil.parseFraction(null)).toBe(0);
            expect(FractionUtil.parseFraction(undefined)).toBe(0);
        });

        test('should handle whitespace', () => {
            expect(FractionUtil.parseFraction(' 1/2 ')).toBe(0.5);
            expect(FractionUtil.parseFraction(' 1-1/2 ')).toBe(1.5);
        });
    });

    describe('formatFraction', () => {
        test('should format whole numbers', () => {
            expect(FractionUtil.formatFraction(12)).toBe('12');
            expect(FractionUtil.formatFraction(0)).toBe('0');
            expect(FractionUtil.formatFraction(40)).toBe('40');
        });

        test('should format halves', () => {
            expect(FractionUtil.formatFraction(0.5)).toBe('1/2');
            expect(FractionUtil.formatFraction(2.5)).toBe('2-1/2');
            expect(FractionUtil.formatFraction(7.5)).toBe('7-1/2');
        });

        test('should format quarters', () => {
            expect(FractionUtil.formatFraction(0.25)).toBe('1/4');
            expect(FractionUtil.formatFraction(0.75)).toBe('3/4');
            expect(FractionUtil.formatFraction(5.75)).toBe('5-3/4');
        });

        test('should format eighths', () => {
            expect(FractionUtil.formatFraction(0.125)).toBe('1/8');
            expect(FractionUtil.formatFraction(0.375)).toBe('3/8');
            expect(FractionUtil.formatFraction(0.625)).toBe('5/8');
            expect(FractionUtil.formatFraction(0.875)).toBe('7/8');
        });

        test('should format sixteenths', () => {
            expect(FractionUtil.formatFraction(1/16)).toBe('1/16');
            expect(FractionUtil.formatFraction(5/16)).toBe('5/16');
            expect(FractionUtil.formatFraction(11/16)).toBe('11/16');
            expect(FractionUtil.formatFraction(13/16)).toBe('13/16');
            expect(FractionUtil.formatFraction(15/16)).toBe('15/16');
        });

        test('should format mixed numbers', () => {
            expect(FractionUtil.formatFraction(1.5)).toBe('1-1/2');
            expect(FractionUtil.formatFraction(12.5)).toBe('12-1/2');
            expect(FractionUtil.formatFraction(10.625)).toBe('10-5/8');
            expect(FractionUtil.formatFraction(8.4375)).toBe('8-7/16');
        });
    });

    describe('isFractional', () => {
        test('should detect clean fractional values', () => {
            expect(FractionUtil.isFractional(0.5)).toBe(true);
            expect(FractionUtil.isFractional(1.5)).toBe(true);
            expect(FractionUtil.isFractional(0.25)).toBe(true);
            expect(FractionUtil.isFractional(0.75)).toBe(true);
            expect(FractionUtil.isFractional(0.125)).toBe(true);
            expect(FractionUtil.isFractional(0.625)).toBe(true);
        });

        test('should not detect non-fractional values', () => {
            expect(FractionUtil.isFractional(0)).toBe(false);
            expect(FractionUtil.isFractional(12)).toBe(false);
            expect(FractionUtil.isFractional(3.333)).toBe(false);
        });
    });

    describe('Utils.parseDimension', () => {
        test('should parse fraction strings in dimension inputs', () => {
            expect(Utils.parseDimension('12')).toBe(12);
            expect(Utils.parseDimension('12-5/8')).toBeCloseTo(12.625, 4);
            expect(Utils.parseDimension('3/4')).toBe(0.75);
            expect(Utils.parseDimension('8-7/16')).toBeCloseTo(8.4375, 4);
        });
    });

    describe('Utils.formatDimensions with fractions', () => {
        test('should format rectangular dimensions as fractions', () => {
            const result = Utils.formatDimensions(
                { H: 12, W: 6, L: 40 },
                'rectangular',
                true
            );
            expect(result).toBe('12"×6"×40"');
        });

        test('should format rectangular dimensions with fractions', () => {
            const result = Utils.formatDimensions(
                { H: 12.5, W: 6.125, L: 40 },
                'rectangular',
                true
            );
            expect(result).toBe('12-1/2"×6-1/8"×40"');
        });

        test('should format rectangular dimensions with common fractions', () => {
            const result = Utils.formatDimensions(
                { H: 12.625, W: 10.75, L: 40 },
                'rectangular',
                true
            );
            expect(result).toBe('12-5/8"×10-3/4"×40"');
        });

        test('should format round dimensions as fractions', () => {
            const result = Utils.formatDimensions(
                { D: 10.5, L: 36 },
                'round',
                true
            );
            expect(result).toBe('Ø10-1/2"×36"');
        });

        test('should format square dimensions as fractions', () => {
            const result = Utils.formatDimensions(
                { W: 14.75, L: 48 },
                'square',
                true
            );
            expect(result).toBe('14-3/4"×14-3/4"×48"');
        });

        test('should format transition dimensions as fractions', () => {
            const result = Utils.formatDimensions(
                { H1: 24, W1: 12.5, H2: 12.5, W2: 6.25, L: 24 },
                'transition',
                true
            );
            expect(result).toBe('24×12-1/2→12-1/2×6-1/4×24"');
        });

        test('should format elbow dimensions as fractions', () => {
            const result = Utils.formatDimensions(
                { D: 10.5, R: 15, A: 45 },
                'elbow',
                true
            );
            expect(result).toBe('Ø10-1/2" R=15" 45°');
        });

        test('should format tee dimensions as fractions', () => {
            const result = Utils.formatDimensions(
                { D: 10.5, D2: 8.25, L: 24 },
                'tee',
                true
            );
            expect(result).toBe('Ø10-1/2"÷Ø8-1/4"×24"');
        });

        test('should still use decimals when fraction mode off', () => {
            const result = Utils.formatDimensions(
                { H: 12.5, W: 6.125, L: 40 },
                'rectangular',
                false
            );
            expect(result).toBe('12.5"×6.125"×40"');
        });
    });

    describe('Integration: parse then format round-trip', () => {
        const fractions = [
            '1/2', '1/4', '3/4', '1/8', '3/8', '5/8', '7/8',
            '1/16', '3/16', '5/16', '7/16', '9/16', '11/16', '13/16', '15/16',
            '1-1/2', '2-1/2', '0-3/4', '12-5/8', '8-7/16'
        ];

        test.each(fractions)('round-trip: %s -> decimal -> fraction', (input) => {
            const decimal = FractionUtil.parseFraction(input);
            const formatted = FractionUtil.formatFraction(decimal);
            expect(FractionUtil.parseFraction(formatted)).toBeCloseTo(decimal, 6);
        });
    });
});
