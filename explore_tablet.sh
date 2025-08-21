#!/bin/bash

# Peloton Tablet Exploration Script
# This script explores the Android tablet to find local Peloton services and data sources

echo "======================================"
echo "Peloton Tablet Exploration"
echo "======================================"
echo "Starting exploration at $(date)"
echo ""

# Check if adb is available
if ! command -v adb &> /dev/null; then
    echo "❌ adb command not found. Please install Android SDK platform tools."
    exit 1
fi

# Check if device is connected
echo "📱 Checking device connection..."
if ! adb devices | grep -q "device$"; then
    echo "❌ No Android device connected or device not authorized."
    echo "Please connect your tablet and ensure USB debugging is enabled."
    exit 1
fi

echo "✅ Device connected: $(adb devices | grep "device$" | cut -f1)"
echo ""

# Create output directory
OUTPUT_DIR="exploration_results_$(date +%Y%m%d_%H%M%S)"
mkdir -p "$OUTPUT_DIR"

echo "📁 Results will be saved to: $OUTPUT_DIR"
echo ""

# Function to save output
save_output() {
    local filename="$1"
    local command="$2"
    echo "🔍 $command"
    eval "$command" | tee "$OUTPUT_DIR/$filename"
    echo "✅ Saved to $OUTPUT_DIR/$filename"
    echo ""
}

echo "======================================"
echo "1. PROCESS DISCOVERY"
echo "======================================"

# List all processes
save_output "processes_all.txt" "adb shell ps"

# Look for Peloton processes specifically
save_output "processes_peloton.txt" "adb shell ps | grep -i peloton"

# Get detailed process info for Peloton processes
echo "📋 Getting detailed info for Peloton processes..."
adb shell ps | grep -i peloton | while read -r line; do
    pid=$(echo "$line" | awk '{print $2}')
    if [ ! -z "$pid" ]; then
        echo "Process ID: $pid"
        adb shell ps -p "$pid" -f >> "$OUTPUT_DIR/process_peloton_details.txt"
        echo "Memory maps for PID $pid:" >> "$OUTPUT_DIR/process_peloton_details.txt"
        adb shell cat /proc/"$pid"/maps 2>/dev/null >> "$OUTPUT_DIR/process_peloton_details.txt"
        echo "----------------------------------------" >> "$OUTPUT_DIR/process_peloton_details.txt"
    fi
done
echo "✅ Saved detailed process info"
echo ""

echo "======================================"
echo "2. NETWORK SERVICE DISCOVERY"
echo "======================================"

# Check open ports and listening services
save_output "network_ports.txt" "adb shell netstat -tlnp"

# Alternative network check
save_output "network_ss.txt" "adb shell ss -tlnp"

# Check for Unix domain sockets
echo "🔍 Looking for Unix domain sockets..."
adb shell find /proc -name "fd" -exec ls -la {} \; 2>/dev/null | grep -i socket | head -20 | tee "$OUTPUT_DIR/unix_sockets.txt"
echo "✅ Saved socket info"
echo ""

echo "======================================"
echo "3. FILE SYSTEM ANALYSIS"
echo "======================================"

# Check if we can access data directory
echo "🔍 Exploring Peloton app data directory..."
if adb shell ls /data/data/com.peloton.activity 2>/dev/null; then
    save_output "peloton_data_dir.txt" "adb shell ls -la /data/data/com.peloton.activity/"
    echo "✅ Found Peloton data directory"

    # Look for databases
    echo "🔍 Looking for SQLite databases..."
    adb shell find /data/data/com.peloton.activity/ -name "*.db" 2>/dev/null | tee "$OUTPUT_DIR/peloton_databases.txt"

    # Check shared preferences
    echo "🔍 Looking for shared preferences..."
    adb shell ls -la /data/data/com.peloton.activity/shared_prefs/ 2>/dev/null | tee "$OUTPUT_DIR/peloton_shared_prefs.txt"

    # Look for cache files
    echo "🔍 Looking for cache files..."
    adb shell ls -la /data/data/com.peloton.activity/cache/ 2>/dev/null | tee "$OUTPUT_DIR/peloton_cache.txt"

else
    echo "❌ Cannot access /data/data/com.peloton.activity/ (may need root or different permissions)"
    echo "This is saved to $OUTPUT_DIR/peloton_data_access.txt"
    echo "❌ Cannot access /data/data/com.peloton.activity/ (may need root or different permissions)" > "$OUTPUT_DIR/peloton_data_access.txt"
fi
echo ""

echo "======================================"
echo "4. SERVICE INSPECTION"
echo "======================================"

# Dump system services
echo "🔍 Dumping system services (looking for Peloton)..."
adb shell dumpsys | grep -i -A5 -B5 peloton | tee "$OUTPUT_DIR/system_services_peloton.txt"

# Check activity manager for services
echo "🔍 Checking activity manager for services..."
adb shell dumpsys activity services | grep -i -A3 -B3 peloton | tee "$OUTPUT_DIR/activity_services_peloton.txt"

# Get all running services
save_output "all_running_services.txt" "adb shell dumpsys activity services"

# Check for content providers
echo "🔍 Looking for content providers..."
adb shell dumpsys | grep -i "content provider" -A10 | tee "$OUTPUT_DIR/content_providers.txt"

echo ""

echo "======================================"
echo "5. PACKAGE INFORMATION"
echo "======================================"

# Get Peloton package info
echo "🔍 Getting Peloton package information..."
adb shell pm list packages | grep -i peloton | tee "$OUTPUT_DIR/peloton_packages.txt"

# Get detailed package info
adb shell pm list packages | grep -i peloton | while read -r line; do
    package=$(echo "$line" | cut -d':' -f2)
    echo "Package: $package"
    adb shell pm dump "$package" | head -30 >> "$OUTPUT_DIR/peloton_package_dump.txt"
    echo "----------------------------------------" >> "$OUTPUT_DIR/peloton_package_dump.txt"
done
echo "✅ Saved package info"
echo ""

echo "======================================"
echo "6. APP INSPECTION"
echo "======================================"

# Check if Peloton app is running
echo "🔍 Checking if Peloton app is currently running..."
adb shell dumpsys activity activities | grep -i -A10 -B10 peloton | tee "$OUTPUT_DIR/peloton_activities.txt"

# Get app permissions
echo "🔍 Getting app permissions..."
adb shell pm list packages | grep -i peloton | while read -r line; do
    package=$(echo "$line" | cut -d':' -f2)
    echo "Permissions for $package:"
    adb shell pm dump "$package" | grep permission >> "$OUTPUT_DIR/peloton_permissions.txt"
    echo "----------------------------------------" >> "$OUTPUT_DIR/peloton_permissions.txt"
done
echo "✅ Saved permissions info"
echo ""

echo "======================================"
echo "7. LOG ANALYSIS"
echo "======================================"

# Get recent logs related to Peloton
echo "🔍 Getting recent logs (last 1000 lines)..."
adb logcat -d -v threadtime | grep -i peloton | tail -50 | tee "$OUTPUT_DIR/peloton_logs.txt"

# Get all logs for deeper analysis
echo "🔍 Getting full logcat for analysis..."
adb logcat -d > "$OUTPUT_DIR/full_logcat.txt"
echo "✅ Saved full logs to $OUTPUT_DIR/full_logcat.txt"
echo ""

echo "======================================"
echo "8. MEMORY AND PERFORMANCE"
echo "======================================"

# Get memory info
echo "🔍 Getting memory information..."
adb shell dumpsys meminfo | grep -i -A10 -B10 peloton | tee "$OUTPUT_DIR/memory_info.txt"

# Get CPU info for Peloton processes
echo "🔍 Getting CPU usage..."
adb shell top -n 1 | grep -i peloton | tee "$OUTPUT_DIR/cpu_usage.txt"

echo ""

echo "======================================"
echo "EXPLORATION COMPLETE"
echo "======================================"
echo "Results saved to: $OUTPUT_DIR/"
echo ""
echo "Key files to examine:"
echo "- processes_peloton.txt (running Peloton processes)"
echo "- network_ports.txt (open ports and services)"
echo "- peloton_data_dir.txt (app data directory contents)"
echo "- peloton_databases.txt (SQLite databases found)"
echo "- system_services_peloton.txt (system services related to Peloton)"
echo "- peloton_logs.txt (recent Peloton-related logs)"
echo ""
echo "Next steps:"
echo "1. Examine the results in $OUTPUT_DIR/"
echo "2. Look for service names, ports, or data sources"
echo "3. Try to identify how the Peloton app accesses workout data"
echo "4. Test different methods to connect to local services"
echo ""
echo "Exploration completed at $(date)"
