#!/bin/bash

# Build and Deploy Peloton Metrics CLI App
echo "======================================"
echo "Peloton Metrics CLI Build Script"
echo "======================================"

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

echo "✅ Device connected: $(adb devices | grep \"device$\" | cut -f1)"

# Build the app
echo ""
echo "🔨 Building the app..."
./gradlew build

if [ $? -ne 0 ]; then
    echo "❌ Build failed!"
    exit 1
fi

echo "✅ Build successful!"

# Install the app
echo ""
echo "📦 Installing app on device (debug)..."
./gradlew :app:installDebug

if [ $? -ne 0 ]; then
    echo "❌ Installation failed!"
    exit 1
fi

echo "✅ App installed successfully!"

# Stop any existing instance
echo ""
echo "🛑 Stopping any running instance..."
adb shell am stopservice -n com.darknoon.peloverlay/.MetricsLoggerService >/dev/null 2>&1 || true
adb shell am force-stop com.darknoon.peloverlay >/dev/null 2>&1 || true

# Start the app
echo ""
echo "🚀 Starting app and background MetricsLoggerService..."
# Bring app to foreground first to satisfy background exec limits on some firmwares
adb shell am start -n com.darknoon.peloverlay/.LauncherActivity >/dev/null 2>&1
# sleep 1
# adb shell am start-foreground-service -n com.darknoon.peloverlay/.MetricsLoggerService >/dev/null 2>&1

if [ $? -ne 0 ]; then
    echo "❌ Failed to start app!"
    exit 1
fi

echo "✅ Service started!"
echo ""
echo "📊 To see the metrics output, run one of these in another terminal:"
echo "   adb logcat -s PELOVERLAY"
echo "   adb logcat -v time | grep -i PELOVERLAY"
echo ""
echo "💡 Or check the console output directly on the device with:"
echo "   adb shell logcat -s PELOVERLAY"
echo ""
echo "🎯 The app logs every second to logcat with tag PELOVERLAY:"
echo "   [ts] alive=true|false rpm=[num] power=[num] resistance=[num]"
echo ""
echo "⏹ To stop the background service:"
echo "   adb shell am stopservice -n com.darknoon.peloverlay/.MetricsLoggerService"
echo "   # If needed to fully stop the app:"
echo "   adb shell am force-stop com.darknoon.peloverlay"
