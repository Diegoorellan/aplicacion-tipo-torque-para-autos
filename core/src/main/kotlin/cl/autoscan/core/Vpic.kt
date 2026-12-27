package cl.autoscan.core

import org.json.JSONObject

class SpecRow(val label: String, val value: String)
class SpecGroup(val title: String, val rows: List<SpecRow>)

/** Ficha técnica desde la base pública vPIC (NHTSA, EE. UU.). */
object Vpic {
    fun url(vin: String) = "https://vpic.nhtsa.dot.gov/api/vehicles/DecodeVinValuesExtended/$vin?format=json"

    fun parse(json: String): Map<String, String> {
        val o = JSONObject(json).getJSONArray("Results").getJSONObject(0)
        return o.keys().asSequence().associateWith { o.optString(it).trim() }.filterValues { it.isNotEmpty() && it != "Not Applicable" && it != "null" }
    }

    private val GROUPS: List<Pair<String, String>> = listOf(
        "Identificación" to "Make=Marca;Model=Modelo;ModelYear=Año;Series=Serie;Series2=Serie 2;Trim=Versión;Trim2=Versión 2;VehicleType=Tipo de vehículo;BodyClass=Carrocería;Doors=Puertas;Windows=Ventanas;DestinationMarket=Mercado de destino;BasePrice=Precio base (US$);SteeringLocation=Volante;VehicleDescriptor=Descriptor del VIN;Note=Notas",
        "Motor" to "DisplacementL=Cilindrada (L);DisplacementCC=Cilindrada (cc);EngineCylinders=Cilindros;EngineConfiguration=Disposición;EngineHP=Potencia (hp);EngineHP_to=Potencia máxima (hp);EngineKW=Potencia (kW);EngineModel=Código de motor;EngineManufacturer=Fabricante del motor;ValveTrainDesign=Distribución;Turbo=Turbo;FuelTypePrimary=Combustible;FuelTypeSecondary=Combustible secundario;FuelInjectionType=Inyección;EngineCycles=Tiempos;CoolingType=Refrigeración;TopSpeedMPH=Velocidad máxima;OtherEngineInfo=Otros datos del motor",
        "Transmisión y tracción" to "TransmissionStyle=Transmisión;TransmissionSpeeds=Marchas;DriveType=Tracción;Axles=Ejes;AxleConfiguration=Configuración de ejes",
        "Eléctrico e híbrido" to "ElectrificationLevel=Electrificación;BatteryType=Tipo de batería;BatteryKWh=Batería (kWh);BatteryV=Voltaje (V);BatteryA=Corriente (A);BatteryCells=Celdas;BatteryModules=Módulos;BatteryPacks=Conjuntos;EVDriveUnit=Unidad motriz;ChargerLevel=Nivel de carga;ChargerPowerKW=Potencia del cargador (kW);BatteryInfo=Otros datos de batería",
        "Dimensiones y peso" to "CurbWeightLB=Peso en vacío;GVWR=Peso bruto máximo;GCWR=Peso bruto combinado;WheelBaseShort=Distancia entre ejes;WheelBaseLong=Distancia entre ejes larga;TrackWidth=Trocha;Seats=Asientos;SeatRows=Filas de asientos;Wheels=Ruedas;WheelSizeFront=Llanta delantera (pulg.);WheelSizeRear=Llanta trasera (pulg.);BedType=Tipo de caja;BedLengthIN=Largo de caja;BodyCabType=Cabina",
        "Frenos y seguridad activa" to "BrakeSystemType=Frenos;BrakeSystemDesc=Detalle de frenos;ABS=ABS;ESC=Control de estabilidad;TractionControl=Control de tracción;TPMS=Presión de neumáticos;DynamicBrakeSupport=Asistencia de frenado;CIB=Frenado automático de emergencia;PedestrianAutomaticEmergencyBraking=Frenado por peatones;RearAutomaticEmergencyBraking=Frenado automático trasero;ForwardCollisionWarning=Alerta de choque frontal;AdaptiveCruiseControl=Crucero adaptativo;LaneDepartureWarning=Alerta de cambio de carril;LaneKeepSystem=Mantención de carril;LaneCenteringAssistance=Centrado de carril;BlindSpotMon=Punto ciego;BlindSpotIntervention=Intervención de punto ciego;RearCrossTrafficAlert=Tráfico cruzado trasero;SAEAutomationLevel=Nivel de automatización;ActiveSafetySysNote=Notas de seguridad",
        "Airbags y protección" to "AirBagLocFront=Airbags frontales;AirBagLocSide=Airbags laterales;AirBagLocCurtain=Airbags de cortina;AirBagLocKnee=Airbags de rodilla;AirBagLocSeatCushion=Airbags de asiento;SeatBeltsAll=Cinturones;Pretensioner=Pretensores;OtherRestraintSystemInfo=Otros sistemas de retención;EDR=Registrador de eventos",
        "Equipamiento" to "KeylessIgnition=Encendido sin llave;RearVisibilitySystem=Cámara trasera;ParkAssist=Asistencia de estacionamiento;DaytimeRunningLight=Luces diurnas;LowerBeamHeadlampLightSource=Tipo de focos;SemiautomaticHeadlampBeamSwitching=Cambio automático de luces;AdaptiveDrivingBeam=Luces altas adaptativas;AdaptiveHeadlights=Focos direccionales;AutoReverseSystem=Ventanas antiatrapamiento;EntertainmentSystem=Entretenimiento;AutomaticPedestrianAlertingSound=Sonido de aviso a peatones",
        "Fabricación" to "Manufacturer=Fabricante;PlantCompanyName=Planta;PlantCity=Ciudad;PlantState=Estado o región;PlantCountry=País",
    )
    private val TR = mapOf("Standard" to "De serie", "Optional" to "Opcional", "Gasoline" to "Gasolina", "Diesel" to "Diésel", "Electric" to "Eléctrico", "In-Line" to "En línea", "V-Shaped" to "En V", "Horizontally opposed (boxer)" to "Bóxer",
        "Automatic" to "Automática", "Manual/Standard" to "Manual", "Continuously Variable Transmission (CVT)" to "CVT (variable continua)", "Dual-Clutch Transmission (DCT)" to "Doble embrague", "PASSENGER CAR" to "Automóvil",
        "MULTIPURPOSE PASSENGER VEHICLE (MPV)" to "SUV o multipropósito", "TRUCK" to "Camioneta o camión", "MOTORCYCLE" to "Motocicleta", "Sedan/Saloon" to "Sedán", "Hatchback/Liftback/Notchback" to "Hatchback", "Coupe" to "Cupé",
        "Sport Utility Vehicle (SUV)/Multi-Purpose Vehicle (MPV)" to "SUV", "Pickup" to "Camioneta", "Convertible/Cabriolet" to "Convertible", "Wagon" to "Station wagon", "4x2" to "4x2 (dos ruedas)", "FWD/Front-Wheel Drive" to "Delantera",
        "RWD/Rear-Wheel Drive" to "Trasera", "AWD/All-Wheel Drive" to "Integral (AWD)", "4WD/4-Wheel Drive/4x4" to "4x4", "Left-Hand Drive (LHD)" to "Izquierda", "Right-Hand Drive (RHD)" to "Derecha", "Yes" to "Sí", "No" to "No",
        "Direct" to "Directo", "Indirect" to "Indirecto", "Manual" to "Manual", "Hydraulic" to "Hidráulicos", "Water" to "Por líquido", "Air" to "Por aire", "1st Row (Driver and Passenger)" to "1.ª fila (conductor y acompañante)",
        "1st and 2nd Rows" to "1.ª y 2.ª fila", "1st and 2nd and 3rd Rows" to "1.ª, 2.ª y 3.ª fila", "All Rows" to "Todas las filas", "Driver Seat Only" to "Solo conductor", "Single Overhead Cam (SOHC)" to "Un árbol de levas (SOHC)",
        "Dual Overhead Cam (DOHC)" to "Doble árbol de levas (DOHC)", "UNITED STATES (USA)" to "Estados Unidos", "MEXICO" to "México", "JAPAN" to "Japón", "GERMANY" to "Alemania", "SOUTH KOREA" to "Corea del Sur", "CANADA" to "Canadá", "BRAZIL" to "Brasil",
        "Stoichiometric Gasoline Direct Injection (SGDI)" to "Directa", "Multipoint Fuel Injection (MPFI)" to "Multipunto", "BEV (Battery Electric Vehicle)" to "100 % eléctrico")

    fun value(key: String, v: String): String {
        val n = v.toDoubleOrNull()
        fun u(k: Double, unit: String) = if (n == null) v else "${Math.round(n * k)} $unit"
        return when (key) {
            "CurbWeightLB" -> u(0.45359, "kg"); "TopSpeedMPH" -> u(1.60934, "km/h")
            "WheelBaseShort", "WheelBaseLong", "TrackWidth", "BedLengthIN" -> u(25.4, "mm")
            "GVWR", "GCWR" -> Regex("\\(([^)]*kg[^)]*)\\)").find(v)?.groupValues?.get(1) ?: v
            else -> TR[v] ?: if (n != null) "%.2f".format(java.util.Locale.US, n).trimEnd('0').trimEnd('.') else v
        }
    }

    fun groups(m: Map<String, String>): List<SpecGroup> = GROUPS.map { (t, defs) ->
        SpecGroup(t, defs.split(';').mapNotNull { d -> val (k, l) = d.split('=', limit = 2); m[k]?.let { SpecRow(l, value(k, it)) } }) }.filter { it.rows.isNotEmpty() }
}
