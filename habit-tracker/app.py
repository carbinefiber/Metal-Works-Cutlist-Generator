#!/usr/bin/env python3
"""Minimal Flask app: serves the habit tracker HTML and exposes a JSON API."""

import json
import os
import uuid
from datetime import datetime, timedelta
from flask import Flask, jsonify, request, send_from_directory, Response
from flask_cors import CORS

app = Flask(__name__, static_folder='.')
CORS(app)

DATA_FILE = '/data/habits.json'
GROUPS = ['morning', 'midday', 'night']
GROUP_LABELS = {'morning': 'Morning', 'midday': 'Mid Day', 'night': 'Night'}

def ensure_data():
    os.makedirs('/data', exist_ok=True)
    if not os.path.exists(DATA_FILE):
        with open(DATA_FILE, 'w') as f:
            json.dump({"habits": []}, f)

def load_data():
    ensure_data()
    with open(DATA_FILE, 'r') as f:
        data = json.load(f)
    # Auto-assign uids to habits missing them (migration from _idx-only)
    for i, habit in enumerate(data['habits']):
        if not habit.get('uid'):
            data['habits'][i]['uid'] = str(uuid.uuid4())
    return data

def save_data(data):
    ensure_data()
    # Assign uids to habits that don't have one
    for i, habit in enumerate(data['habits']):
        if 'uid' not in habit or not habit.get('uid'):
            data['habits'][i]['uid'] = str(uuid.uuid4())
    with open(DATA_FILE, 'w') as f:
        json.dump(data, f)

def get_week_dates(weeks_offset=0):
    """Return 5 weekdays (Mon-Fri) starting from the given week offset."""
    today = datetime.now()
    monday = today - timedelta(days=(today.weekday() + 1)) + timedelta(weeks=weeks_offset)
    return [(monday + timedelta(days=i)).strftime('%Y-%m-%d') for i in range(5)]

def get_consecutive_dates(start_date_str):
    """Return 5 consecutive calendar days starting from start_date_str (YYYY-MM-DD)."""
    start = datetime.strptime(start_date_str, '%Y-%m-%d')
    return [(start + timedelta(days=i)).strftime('%Y-%m-%d') for i in range(5)]

def format_date_short(d):
    dt = datetime.strptime(d, '%Y-%m-%d')
    return dt.strftime('%b %d')

@app.route('/')
def serve_html():
    with open('index.html', 'r') as f:
        html = f.read()
    timestamp = int(datetime.now().timestamp())
    html = html.replace('<body>', '<body data-bust="' + str(timestamp) + '">', 1)
    html = html.replace('<script>', '<script data-bust="' + str(timestamp) + '">', 1)
    return Response(html, mimetype='text/html', headers={
        'Cache-Control': 'no-cache, no-store, must-revalidate',
        'Pragma': 'no-cache',
        'Expires': '0'
    })

@app.route('/api/habits', methods=['GET'])
def get_habits():
    """GET /api/habits?week_offset=N -> old-style weekly view.
       GET /api/habits?date=YYYY-MM-DD -> new sliding window view.
    """
    data = load_data()
    today_str = datetime.now().strftime('%Y-%m-%d')

    dates = []
    week_label = ''

    if 'date' in request.args:
        dates = get_consecutive_dates(request.args['date'])
        week_label = 'Week of ' + format_date_short(dates[0]) + ' - ' + format_date_short(dates[4])
    else:
        week_offset = int(request.args.get('week_offset', 0))
        dates = get_week_dates(week_offset)
        week_label = 'Week of ' + format_date_short(dates[0]) + ' - ' + format_date_short(dates[4])

    # Group habits by time of day
    groups = {g: [] for g in GROUPS}
    for habit in data['habits']:
        group = habit.get('group', 'morning')
        if group not in GROUPS:
            group = 'morning'
        checks = habit.get('checks', {})
        week_checks = {d: True for d in dates if d in checks and checks[d]}
        groups[group].append({
            'name': habit['name'],
            'group': group,
            'checks': week_checks,
            'idx': habit.get('_idx', 0),
            'uid': habit.get('uid', '')
        })

    # Build response with grouped data
    grouped_result = {}
    total_cells = 0
    total_checked = 0
    for g in GROUPS:
        habs = groups[g]
        g_checked = sum(1 for h in habs for d in dates if d in h.get('checks', {}))
        g_total = len(habs) * 5
        total_checked += g_checked
        total_cells += g_total
        pct = int(round(g_checked / g_total * 100)) if g_total > 0 else 0
        grouped_result[g] = {'habits': habs, 'completion_pct': pct}

    return jsonify({
        'week_dates': dates,
        'week_label': week_label,
        'today_date': today_str,
        'groups': grouped_result,
        'stats': {
            'total_habits': sum(len(groups[g]) for g in GROUPS),
            'completion_pct': int(round(total_checked / total_cells * 100)) if total_cells > 0 else 0,
            'checked': total_checked,
            'total_cells': total_cells
        }
    })

@app.route('/api/habits', methods=['POST'])
def add_habit():
    data = load_data()
    body = request.json
    name = body.get('name', '').strip()
    if not name:
        return jsonify({'error': 'name is required'}), 400
    group = body.get('group', 'morning')
    if group not in GROUPS:
        group = 'morning'
    data['habits'].append({'uid': str(uuid.uuid4()), 'name': name, 'group': group, 'checks': {}, '_idx': len(data['habits'])})
    save_data(data)
    return jsonify({'ok': True, 'habits': data['habits']})

@app.route('/api/habits/<string:uid>', methods=['PUT'])
def update_habit(uid):
    data = load_data()
    for i, h in enumerate(data['habits']):
        if h.get('uid') == uid:
            body = request.json
            if 'name' in body:
                data['habits'][i]['name'] = body['name']
            if 'checks' in body:
                if 'checks' not in data['habits'][i]:
                    data['habits'][i]['checks'] = {}
                data['habits'][i]['checks'].update(body['checks'])
            if 'group' in body and body['group'] in GROUPS:
                data['habits'][i]['group'] = body['group']
            data['habits'][i]['_idx'] = i
            save_data(data)
            return jsonify({'ok': True})
    return jsonify({'error': 'not found'}), 404

@app.route('/api/habits/<string:uid>', methods=['DELETE'])
def delete_habit(uid):
    data = load_data()
    for i, h in enumerate(data['habits']):
        if h.get('uid') == uid:
            data['habits'].pop(i)
            return jsonify({'ok': True})
    return jsonify({'error': 'not found'}), 404

if __name__ == '__main__':
    ensure_data()
    app.run(host='0.0.0.0', port=5000)
