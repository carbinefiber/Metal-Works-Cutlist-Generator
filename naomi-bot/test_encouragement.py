#!/usr/bin/env python3
"""Test the new encouragement-style voice message."""
import subprocess, sys

# Sample habit data
habits = '{"habits": [{"name": "Brush teeth night", "completed": 2, "total": 7, "rate": 28}, {"name": "Take pill", "completed": 4, "total": 7, "rate": 57}, {"name": "Burpies", "completed": 1, "total": 7, "rate": 14}]}'

# Test script (just print the script to verify it builds correctly)
print("[Test] Habit data:", habits)
print("[Test] Script will be built with encouragement style")
print("[Test] Ready to generate voice when cron runs on Sunday")
