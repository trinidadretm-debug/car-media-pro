package com.carmedia.pro.core.vehicle

import com.carmedia.pro.data.model.CanBusEvent
import com.carmedia.pro.data.model.SteeringWheelKeyMapping
import com.carmedia.pro.data.model.VehicleProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

interface CanBusAdapter {
    fun connect()
    fun disconnect()
    fun observeEvents(): SharedFlow<CanBusEvent>
}

class SimulatedCanBusAdapter(private val scope: CoroutineScope) : CanBusAdapter {
    private val _events = MutableSharedFlow<CanBusEvent>(extraBufferCapacity = 64)
    private var isConnected = false

    override fun connect() {
        isConnected = true
    }

    override fun disconnect() {
        isConnected = false
    }

    override fun observeEvents(): SharedFlow<CanBusEvent> = _events.asSharedFlow()

    fun emitSampleCanPacket(id: Int, hexData: String, commandDescription: String) {
        if (!isConnected) return
        scope.launch(Dispatchers.Default) {
            _events.emit(
                CanBusEvent(
                    id = id,
                    dataHex = hexData,
                    decodedCommand = commandDescription
                )
            )
        }
    }
}

interface SteeringWheelAdapter {
    fun observeCommands(): SharedFlow<String>
}

object VehicleProfiles {
    val profiles = listOf(
        VehicleProfile("kia_sportage", "Kia Sportage", "CAN High 500kbps (Hyundai/Kia MANDO)", 500, true),
        VehicleProfile("jeep_renegade", "Jeep Grand Cherokee", "CAN-C 500kbps (FCA PowerNet)", 500, false),
        VehicleProfile("hyundai_tucson", "Hyundai Tucson", "CAN 500kbps (C-CAN)", 500, false),
        VehicleProfile("toyota_rav4", "Toyota RAV4", "CAN 500kbps (Toyota OBD/Radio Bus)", 500, false),
        VehicleProfile("honda_crv", "Honda CR-V", "F-CAN / B-CAN Gateway", 500, false),
        VehicleProfile("nissan_qashqai", "Nissan Qashqai", "CAN 500kbps (Renault-Nissan Alliance)", 500, false),
        VehicleProfile("generic_android", "Unidad Android Universal", "Resistive Key Matrix / KEY1+KEY2", 0, false),
        VehicleProfile("custom_learn", "Personalizado (Aprendizaje)", "Custom CAN / Keycode Mapper", 500, false)
    )

    val defaultKeyMappings = listOf(
        SteeringWheelKeyMapping("VOL+", "VOLUME_UP", 24),
        SteeringWheelKeyMapping("VOL-", "VOLUME_DOWN", 25),
        SteeringWheelKeyMapping("NEXT", "NEXT_TRACK", 87),
        SteeringWheelKeyMapping("PREV", "PREVIOUS_TRACK", 88),
        SteeringWheelKeyMapping("CH+", "NEXT_TRACK", 166), // KEYCODE_CHANNEL_UP
        SteeringWheelKeyMapping("CH-", "PREVIOUS_TRACK", 167), // KEYCODE_CHANNEL_DOWN
        // Las flechas del D-pad (19-22) NO se mapean: las usan la perilla/mando para navegar la interfaz
        // y el teclado dentro de los buscadores.
        SteeringWheelKeyMapping("NAV_NEXT", "NEXT_TRACK", 261), // KEYCODE_NAVIGATE_NEXT
        SteeringWheelKeyMapping("NAV_PREV", "PREVIOUS_TRACK", 260), // KEYCODE_NAVIGATE_PREVIOUS
        SteeringWheelKeyMapping("PLAY/PAUSE", "PLAY_PAUSE", 85),
        SteeringWheelKeyMapping("PLAY", "PLAY", 126),
        SteeringWheelKeyMapping("PAUSE", "PAUSE", 127),
        SteeringWheelKeyMapping("STOP", "PAUSE", 86),
        // Android no define una tecla MODE; algunas unidades envían TV_INPUT (178) o MEDIA_RECORD (130)
        SteeringWheelKeyMapping("SOURCE", "CHANGE_SOURCE", 178),
        SteeringWheelKeyMapping("MODE", "CHANGE_SOURCE", 130),
        SteeringWheelKeyMapping("MUTE", "MUTE", 164)
    )
}

class VehicleControlManager(private val scope: CoroutineScope) {
    val canBusAdapter = SimulatedCanBusAdapter(scope)
    private var currentProfile: VehicleProfile = VehicleProfiles.profiles.first()
    var isLearnModeActive: Boolean = false

    private val _commands = MutableSharedFlow<String>(extraBufferCapacity = 32)
    val commands: SharedFlow<String> = _commands.asSharedFlow()

    init {
        canBusAdapter.connect()
    }

    fun setVehicleProfile(profile: VehicleProfile) {
        currentProfile = profile
    }

    fun getCurrentProfile(): VehicleProfile = currentProfile

    fun isMappedKey(keyCode: Int): Boolean =
        VehicleProfiles.defaultKeyMappings.any { it.keyCode == keyCode }

    /**
     * Ejecuta la acción de una tecla del volante/unidad. [repeatCount] > 0 indica tecla mantenida:
     * solo el volumen se repite; el resto actúa una vez por pulsación (evita saltar muchas pistas).
     */
    fun handleKeyEvent(keyCode: Int, repeatCount: Int = 0): Boolean {
        val mapping = VehicleProfiles.defaultKeyMappings.find { it.keyCode == keyCode } ?: return false
        val repeatable = mapping.assignedAction == "VOLUME_UP" || mapping.assignedAction == "VOLUME_DOWN"
        if (repeatCount == 0 || repeatable) {
            scope.launch {
                _commands.emit(mapping.assignedAction)
            }
        }
        return true
    }

    fun dispatchCommand(action: String) {
        scope.launch {
            _commands.emit(action)
        }
    }
}
