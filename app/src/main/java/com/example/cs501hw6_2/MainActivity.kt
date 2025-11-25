package com.example.cs501hw6_2

import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
// Make sure this matches your actual Theme file name in ui/theme/Theme.kt
// If red, delete this line and press Alt+Enter on CS501Hw6_2Theme below
import com.example.cs501hw6_2.ui.theme.CS501Hw6_2Theme
import kotlin.math.pow
import kotlin.math.roundToInt

class MainActivity : ComponentActivity(), SensorEventListener {

    private lateinit var sensorManager: SensorManager
    private var pressureSensor: Sensor? = null
    private var accelerometer: Sensor? = null
    private var magnetometer: Sensor? = null
    private var gyroscope: Sensor? = null

    // --- State Variables ---

    // Q1: Altimeter
    private var _pressure by mutableStateOf(1013.25f)

    // Q2: Compass & Level (Orientation)
    private var gravityValues = FloatArray(3)
    private var geomagneticValues = FloatArray(3)

    // Resulting orientation angles (in degrees)
    private var _azimuth by mutableStateOf(0f) // Compass direction
    private var _pitch by mutableStateOf(0f)   // Tilt up/down
    private var _roll by mutableStateOf(0f)    // Tilt left/right

    // Q2: Gyroscope (Raw rotation speed)
    private var _gyroX by mutableStateOf(0f)
    private var _gyroY by mutableStateOf(0f)
    private var _gyroZ by mutableStateOf(0f)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // 1. Initialize Sensors
        sensorManager = getSystemService(SENSOR_SERVICE) as SensorManager
        pressureSensor = sensorManager.getDefaultSensor(Sensor.TYPE_PRESSURE)
        accelerometer = sensorManager.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        magnetometer = sensorManager.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        gyroscope = sensorManager.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

        setContent {
            CS501Hw6_2Theme {
                MainAppScreen(
                    pressure = _pressure,
                    azimuth = _azimuth,
                    pitch = _pitch,
                    roll = _roll,
                    gyroX = _gyroX,
                    gyroY = _gyroY,
                    gyroZ = _gyroZ
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Register all listeners
        pressureSensor?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
        accelerometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        magnetometer?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) }
        gyroscope?.let { sensorManager.registerListener(this, it, SensorManager.SENSOR_DELAY_UI) }
    }

    override fun onPause() {
        super.onPause()
        sensorManager.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent?) {
        event?.let {
            when (it.sensor.type) {
                Sensor.TYPE_PRESSURE -> {
                    _pressure = it.values[0]
                }
                Sensor.TYPE_ACCELEROMETER -> {
                    // Copy values for orientation calculation
                    System.arraycopy(it.values, 0, gravityValues, 0, it.values.size)
                    updateOrientation()
                }
                Sensor.TYPE_MAGNETIC_FIELD -> {
                    // Copy values for orientation calculation
                    System.arraycopy(it.values, 0, geomagneticValues, 0, it.values.size)
                    updateOrientation()
                }
                Sensor.TYPE_GYROSCOPE -> {
                    // Gyro measures rate of rotation (rad/s)
                    _gyroX = it.values[0]
                    _gyroY = it.values[1]
                    _gyroZ = it.values[2]
                }
            }
        }
    }

    private fun updateOrientation() {
        val R = FloatArray(9)
        val I = FloatArray(9)

        // This is the "Magic" function that combines Accel and Magnet to get valid rotation
        if (SensorManager.getRotationMatrix(R, I, gravityValues, geomagneticValues)) {
            val orientation = FloatArray(3)
            SensorManager.getOrientation(R, orientation)

            // Convert radians to degrees
            var az = Math.toDegrees(orientation[0].toDouble()).toFloat() // Azimuth (Compass)
            var pi = Math.toDegrees(orientation[1].toDouble()).toFloat() // Pitch (Head tilt)
            var ro = Math.toDegrees(orientation[2].toDouble()).toFloat() // Roll (Side tilt)

            // Normalize Azimuth to be 0-360
            if (az < 0) az += 360f

            _azimuth = az
            _pitch = pi
            _roll = ro
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
}

@Composable
fun MainAppScreen(
    pressure: Float,
    azimuth: Float,
    pitch: Float,
    roll: Float,
    gyroX: Float, gyroY: Float, gyroZ: Float
) {
    var selectedTab by remember { mutableIntStateOf(0) }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    label = { Text("Q1: Altimeter") },
                    icon = { Text("⛰️") }
                )
                NavigationBarItem(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    label = { Text("Q2: Compass") },
                    icon = { Text("🧭") }
                )
            }
        }
    ) { innerPadding ->
        Box(modifier = Modifier.padding(innerPadding)) {
            if (selectedTab == 0) {
                AltimeterScreen(pressure)
            } else {
                CompassLevelScreen(azimuth, pitch, roll, gyroX, gyroY, gyroZ)
            }
        }
    }
}

// --- Q1: ALTIMETER CODE ---
@Composable
fun AltimeterScreen(pressure: Float) {
    val altitude = 44330f * (1 - (pressure / 1013.25f).toDouble().pow(1 / 5.255))
    val darknessFactor = (altitude / 5000).coerceIn(0.0, 1.0)
    val backgroundColor = Color(
        red = (0.5f * (1 - darknessFactor)).toFloat(),
        green = (0.7f * (1 - darknessFactor)).toFloat(),
        blue = (0.9f * (1 - darknessFactor)).toFloat()
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(backgroundColor)
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Altimeter", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Color.White)
        Spacer(modifier = Modifier.height(30.dp))
        Text("Pressure: ${"%.1f".format(pressure)} hPa", fontSize = 20.sp, color = Color.White)
        Text("${"%.1f".format(altitude)} m", fontSize = 60.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

// --- Q2: COMPASS & LEVEL UI ---
@Composable
fun CompassLevelScreen(
    azimuth: Float,
    pitch: Float,
    roll: Float,
    gyroX: Float, gyroY: Float, gyroZ: Float
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF121212)) // Dark Sci-fi background
            .padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceEvenly
    ) {
        // --- COMPASS SECTION ---
        Text("COMPASS", color = Color.Cyan, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)

        Box(contentAlignment = Alignment.Center) {
            // Static outer ring
            Canvas(modifier = Modifier.size(200.dp)) {
                drawCircle(color = Color.DarkGray, style = Stroke(width = 5f))
                // Draw N/E/S/W labels markers (simplified as lines)
                drawLine(Color.Gray, start = Offset(size.width/2, 0f), end = Offset(size.width/2, 20f), strokeWidth = 3f)
                drawLine(Color.Gray, start = Offset(size.width, size.height/2), end = Offset(size.width-20f, size.height/2), strokeWidth = 3f)
                drawLine(Color.Gray, start = Offset(size.width/2, size.height), end = Offset(size.width/2, size.height-20f), strokeWidth = 3f)
                drawLine(Color.Gray, start = Offset(0f, size.height/2), end = Offset(20f, size.height/2), strokeWidth = 3f)
            }

            // Rotating Needle
            // We rotate by -azimuth because if phone points 90 deg (East),
            // the needle needs to rotate -90 to keep pointing North relative to the screen.
            Canvas(modifier = Modifier.size(180.dp)) {
                rotate(degrees = -azimuth) {
                    // Red tip (North)
                    drawPath(
                        path = Path().apply {
                            moveTo(size.width / 2, 20f)
                            lineTo(size.width / 2 + 15f, size.height / 2)
                            lineTo(size.width / 2 - 15f, size.height / 2)
                            close()
                        },
                        color = Color.Red
                    )
                    // White tail (South)
                    drawPath(
                        path = Path().apply {
                            moveTo(size.width / 2, size.height - 20f)
                            lineTo(size.width / 2 + 15f, size.height / 2)
                            lineTo(size.width / 2 - 15f, size.height / 2)
                            close()
                        },
                        color = Color.White
                    )
                }
            }
            Text("${azimuth.roundToInt()}°", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
        }

        HorizontalDivider(color = Color.DarkGray)

        // --- LEVEL SECTION ---
        Text("DIGITAL LEVEL", color = Color.Green, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)

        // Visual Bubble Level
        Box(
            modifier = Modifier
                .width(200.dp)
                .height(60.dp)
                .clip(RoundedCornerShape(30.dp))
                .background(Color.DarkGray),
            contentAlignment = Alignment.Center
        ) {
            // Center Line
            Box(modifier = Modifier.width(2.dp).height(40.dp).background(Color.Black))

            // The Bubble moves based on Roll (Left/Right tilt)
            // Roll is roughly -90 to 90. We map it to pixel offset.
            val bubbleOffset = (roll * 2).coerceIn(-90f, 90f) // limit movement

            Box(
                modifier = Modifier
                    .offset(x = bubbleOffset.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Green)
            )
        }

        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp)) {
            Text("Pitch: ${pitch.roundToInt()}°", color = Color.LightGray)
            Text("Roll: ${roll.roundToInt()}°", color = Color.LightGray)
        }

        HorizontalDivider(color = Color.DarkGray)

        // --- GYROSCOPE DATA ---
        Text("GYROSCOPE RAW", color = Color.Yellow, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            GyroData("X", gyroX)
            GyroData("Y", gyroY)
            GyroData("Z", gyroZ)
        }
    }
}

@Composable
fun GyroData(label: String, value: Float) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, color = Color.Yellow, fontWeight = FontWeight.Bold)
        Text("%.2f".format(value), color = Color.White, fontSize = 12.sp)
    }
}

@Preview(showBackground = true)
@Composable
fun DefaultPreview() {
    CS501Hw6_2Theme {
        MainAppScreen(1013.25f, 0f, 0f, 0f, 0f, 0f, 0f)
    }
}