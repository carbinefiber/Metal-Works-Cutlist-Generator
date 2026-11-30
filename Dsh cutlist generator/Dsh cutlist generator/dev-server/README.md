# HVAC Cutlist Generator - Development Version

This is the browser-based development version of the HVAC Cutlist Generator app.

## Quick Start

### Option 1: Node.js Server
```bash
cd dev-server
node server.js
```
Then visit: http://localhost:8080

### Option 2: Custom Server (when port 8080 is occupied)
```bash
cd dev-server
node -e "
const http = require('http');
const fs = require('fs');
const path = require('path');
const PORT = 4000;
const ROOT = '.';
const MIME_TYPES = {'.html': 'text/html', '.css': 'text/css', '.js': 'application/javascript'};
const server = http.createServer((req, res) => {
    let filePath = path.join(ROOT, req.url === '/' ? '/index.html' : req.url);
    const ext = path.extname(filePath);
    const contentType = MIME_TYPES[ext] || 'text/plain';
    fs.readFile(filePath, (error, content) => {
        if (error) { res.writeHead(404); res.end('File not found'); }
        else { res.writeHead(200, { 'Content-Type': contentType }); res.end(content, 'utf-8'); }
    });
});
server.listen(PORT, () => console.log('HVAC Cutlist Generator running at http://localhost:' + PORT));
"
```
Then visit: http://localhost:4000

### Option 3: Python Server (if Node.js not available)
```bash
cd dev-server
python -m http.server 8080
```
Then visit: http://localhost:8080

### Option 4: VS Code Live Server
1. Install "Live Server" extension
2. Right-click index.html → Open with Live Server

## Features Working

✅ Real-time 3D isometric preview (Three.js)
✅ Duct type selection (Rectangular, Round, Square, Transition, Elbow, Tee)
✅ Dimension input fields (H, W, L, D, R, A, H1, W1, H2, W2)
✅ Real-time 3D scaling as you type
✅ Quantity input
✅ Custom label field
✅ Connection type selection (Flange, S&D, Drive, No Connection)
✅ Flange size input (when flange selected)
✅ Notes field
✅ Validation system (green/red status)
✅ Add to cutlist (only when valid)
✅ Cutlist management (edit, delete, reorder)
✅ Search/filter cutlist items
✅ Export to CSV
✅ Print/PDF export (print-optimized styles)
✅ Local storage persistence
✅ Mobile-responsive design
✅ Touch-friendly interface (large buttons)

## Usage

1. Open in browser
2. Select a duct type from the dropdown
3. Enter dimensions (fields appear based on duct type)
4. Watch the 3D preview scale in real-time
5. Add quantity, label, connection type, and notes
6. Click "Add to Cutlist" when dimensions are valid (green status)
7. Switch to Cutlist tab to manage items
8. Use search to filter items
9. Export to CSV or Print to PDF

## Testing

- Test on multiple devices (mobile, tablet, desktop)
- Test all duct types
- Test adding/editing/deleting items
- Test CSV export
- Test Print/PDF export
- Test localStorage persistence (close/reopen browser)

## Project Structure

```
Dsh cutlist generator/
├── dev-server/
│   ├── index.html      # Main HTML file (10.9 KB)
│   ├── styles.css      # All styles (12.8 KB)
│   ├── app.js          # Main application logic (29.3 KB)
│   ├── server.js       # Simple dev server
│   └── README.md       # This file
├── public/             # Static assets directory
├── src/                # Source code directory
├── Dockerfile          # Docker configuration
├── package.json        # Project dependencies
└── PROJECT_BLUEPRINT.md # Project documentation
```

## Browser Compatibility

Works in all modern browsers:
- Chrome 90+
- Firefox 88+
- Safari 14+
- Edge 90+

## Development Tips

- All changes require manual reload (no HMR in dev mode)
- Open DevTools (F12) to see console logs
- Use browser storage inspector for localStorage
- Test on mobile by accessing localhost on your phone
