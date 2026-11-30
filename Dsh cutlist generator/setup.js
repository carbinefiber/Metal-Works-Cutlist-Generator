// Jest setup file - mock browser APIs not available in Node.js
global.window = global;
global.document = {
    createElement: () => ({
        setAttribute: () => {},
        addEventListener: () => {},
        removeEventListener: () => {},
        appendChild: () => {},
        remove: () => {},
        classList: { add: () => {}, remove: () => {}, contains: () => false },
        style: {},
        textContent: '',
        getBoundingClientRect: () => ({ left: 0, top: 0, width: 0, height: 0 })
    }),
    getElementById: () => null,
    querySelector: () => null,
    querySelectorAll: () => [],
    createEvent: () => ({ initEvent: () => {} }),
    dispatchEvent: () => {}
};
global.navigator = { userAgent: 'Node.js', platform: 'Node.js' };
global.self = global;
global.localstorage = {};

// Mock localStorage
const mockLocalStorage = {
    getItem: (key) => mockLocalStorage[key] || null,
    setItem: (key, value) => { mockLocalStorage[key] = value.toString(); },
    removeItem: (key) => { delete mockLocalStorage[key]; },
    clear: () => { Object.keys(mockLocalStorage).forEach(key => delete mockLocalStorage[key]); }
};

Object.defineProperty(global, 'localStorage', {
    value: mockLocalStorage,
    writable: true,
    configurable: true
});

// Mock console.warn to suppress output during tests
const originalWarn = console.warn;
global.console.warn = (...args) => {
    // Only show warnings that are not from the app's error handling
    if (args[0] && !args[0].includes('localStorage')) {
        originalWarn.apply(console, args);
    }
};
