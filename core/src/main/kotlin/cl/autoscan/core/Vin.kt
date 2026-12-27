package cl.autoscan.core

class VinInfo(val vin: String, val maker: String?, val country: String?, val region: String?, val year: Int?, val checkOk: Boolean,
              val wmi: String, val descriptor: String, val plant: Char, val serial: String)

object Vin {
    private const val CH = "ABCDEFGHJKLMNPRSTUVWXYZ1234567890"
    fun clean(s: String) = s.uppercase().filter { it.isLetterOrDigit() }
    fun isValid(v: String) = v.length == 17 && v.all { it in CH } && v.toSet().size > 3

    fun checkDigit(v: String): Char {
        val w = intArrayOf(8, 7, 6, 5, 4, 3, 2, 10, 0, 9, 8, 7, 6, 5, 4, 3, 2)
        val s = v.withIndex().sumOf { (i, c) -> w[i] * if (c.isDigit()) c.digitToInt() else "12345678 12345 7 923456789"["ABCDEFGHIJKLMNOPQRSTUVWXYZ".indexOf(c)].let { if (it == ' ') 0 else it.digitToInt() } } % 11
        return if (s == 10) 'X' else '0' + s
    }

    /** Año probable: el carácter 10 se repite cada 30 años y algunas marcas fuera de Norteamérica no lo usan. */
    fun year(v: String, now: Int = java.time.Year.now().value): Int? {
        val i = "ABCDEFGHJKLMNPRSTVWXY123456789".indexOf(v[9]).takeIf { it >= 0 } ?: return null
        return listOf(2040, 2010, 1980).map { it + i }.firstOrNull { it <= now + 1 }
    }

    fun decode(v: String): VinInfo? {
        if (!isValid(v)) return null
        val w = v.take(3)
        return VinInfo(v, MAKERS[w] ?: MAKERS[w.take(2)], country(v), when (v[0]) { in 'A'..'C' -> "África"; in 'H'..'R' -> "Asia"; in 'S'..'Z' -> "Europa"; in '1'..'5', '7' -> "Norteamérica"; '6' -> "Oceanía"; else -> "Sudamérica" },
            // Peugeot, Citroën, DS y Renault no codifican el año en el VIN de forma confiable.
            if (v.startsWith("VF") || v.startsWith("VR")) null else year(v), checkDigit(v) == v[8], w, v.substring(3, 8), v[10], v.substring(11))
    }

    private fun country(v: String): String? {
        val a = v[0]; val o = CH.indexOf(v[1])
        fun r(x: Char, y: Char) = o in CH.indexOf(x)..CH.indexOf(y)
        return when (a) {
            '1', '4', '5', '7' -> "Estados Unidos"; '2' -> "Canadá"; '3' -> if (r('A', '7')) "México" else null; 'J' -> "Japón"; 'L', 'H' -> "China"; 'W' -> "Alemania"
            'K' -> if (r('L', 'R')) "Corea del Sur" else null; 'M' -> if (r('A', 'E')) "India" else if (r('F', 'K')) "Indonesia" else if (r('L', 'R')) "Tailandia" else null
            'P' -> if (r('A', 'E')) "Filipinas" else if (r('L', 'R')) "Malasia" else null; 'R' -> if (r('F', 'K')) "Taiwán" else null
            'S' -> if (r('A', 'M')) "Reino Unido" else if (r('N', 'T')) "Alemania" else if (r('U', 'Z')) "Polonia" else null
            'T' -> if (r('J', 'P')) "República Checa" else if (r('R', 'V')) "Hungría" else if (r('A', 'H')) "Suiza" else null
            'U' -> if (r('U', 'Z')) "Rumania" else null; 'V' -> if (r('A', 'E')) "Austria" else if (r('F', 'R')) "Francia" else if (r('S', 'W')) "España" else null
            'X' -> if (r('L', 'R')) "Países Bajos" else if (r('S', 'W') || r('3', '0')) "Rusia" else null
            'Y' -> if (r('A', 'E')) "Bélgica" else if (r('S', 'W')) "Suecia" else null; 'Z' -> if (r('A', 'R')) "Italia" else null
            'N' -> if (r('L', 'R')) "Turquía" else null; '6' -> "Australia"
            '8' -> if (r('A', 'E')) "Argentina" else if (r('F', 'J')) "Chile" else if (r('L', 'N')) "Ecuador" else if (r('X', '2')) "Venezuela" else null
            '9' -> if (r('A', 'E') || r('3', '9')) "Brasil" else if (r('F', 'J')) "Colombia" else null
            'A' -> if (r('A', 'H')) "Sudáfrica" else null; else -> null
        }
    }

    private val MAKERS: Map<String, String> = """
Toyota=JT 4T1 4T3 5TD 5TF 5YF 2T1 2T3 3TM 8AJ 9BR MR0 MHF SB1 VNK LFM LVG;Lexus=JTH 2T2 58A;Nissan=JN1 JN8 JN6 1N4 1N6 5N1 3N1 3N6 3N8 94D SJN VSK MNT LGB MDH;
Honda=JHM JHL 1HG 2HG 5FN 5J6 19X 3HG 93H SHH MRH LVH LHG;Acura=19U JH4;Mazda=JM1 JM3 JM6 JM7 JMZ 3MZ 3MD MM7 MM8;Mitsubishi=JA3 JA4 JMB JMY JMF MMB MMC 4A3 93X;
Suzuki=JS2 JS3 JSA MA3 MBH TSM MMS;Subaru=JF1 JF2 4S3 4S4;Isuzu=JAA JAC JAL MPA;Daihatsu=JDA MHK;Hyundai=KMH KM8 KMF KMJ 5NP 5NM 3KP MAL MAK NLH TMA 9BH LBE;Kia=KNA KNC KND KNE KNH 5XX 5XY 3KP U5Y U6Y 9BK LJD MZB;
SsangYong / KGM=KPT KPA KPB;Chevrolet (Corea)=KL1 KLA KL8;Renault Samsung=KNM;Chevrolet=1G1 1GC 1GN 2G1 3G1 3GN 3GC 9BG 8AG 8LA 8Z1 9GA LSG;GMC=1GT 1GK 3GT 2GT;Cadillac=1G6 1GY;Buick=1G4 5GA;
Ford=1FA 1FB 1FC 1FD 1FM 1FT 2FA 2FM 3FA 3FM 3FT 9BF 8AF WF0 MNA MAJ LVS NM0 6FP;Lincoln=5LM 1LN 3LN;Chrysler=1C3 2C3 1C4 2C4;Dodge=1B3 2B3 3C4 3D4 1D7;RAM=1C6 3C6 3C7;Jeep=1J4 1J8 988 ZAC;
Tesla=5YJ 7SA LRW XP7;Volkswagen=WVW WVG WV1 WV2 1VW 3VW 9BW 8AW LSV LFV AAV;Audi=WAU WA1 WUA TRU LFV;SEAT / Cupra=VSS;Škoda=TMB;Porsche=WP0 WP1;BMW=WBA WBS WBY WBX 5UX 5YM 4US 3MW LBV;MINI=WMW;
Mercedes-Benz=WDB WDC WDD WDF W1K W1N W1V 4JG 55S 9BM 8AC LE4;Smart=WME HES;Opel=W0L W0V;Peugeot=VF3 VR3 936 8AD;Citroën=VF7 VR7 935 8BC;DS=VR1;Renault=VF1 VF2 93Y 8A1 9FB MEE;Dacia=UU1 UU5;
Fiat=ZFA 9BD 8AP 3C3;Alfa Romeo=ZAR;Lancia=ZLA;Iveco=ZCF;Ferrari=ZFF;Lamborghini=ZHW ZPB;Maserati=ZAM ZN6;Volvo=YV1 YV4 LYV;Saab=YS3;Jaguar=SAJ SAD;Land Rover=SAL;Lotus=SCC;Bentley=SCB;Rolls-Royce=SCA;McLaren=SBM;Aston Martin=SCF;MG=LSJ SDP;
Chery=LVV LVT LVU;Great Wall / Haval=LGW;Geely=LB3 L6T L10;Changan=LS5 LS4;JAC=LJ1;BYD=LGX LC0;Dongfeng=LGJ LVZ;BAIC=LNB;Brilliance=LSY;Foton=LVA LVB LVC;Maxus=LSF LSK;JMC=LEF;GAC=LMG;FAW=LFP;ZX Auto=LTA;Lada=XTA;
Mahindra=MA1;Tata=MAT;Harley-Davidson=1HD 5HD;Yamaha=JYA;Kawasaki=JKA;Royal Enfield=ME3
""".trim().split(';').flatMap { e -> val (n, c) = e.trim().split('='); c.split(' ').map { it to n } }.reversed().toMap()
}
