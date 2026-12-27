import sys
out=sys.argv[1]
C={}
def c(k,sev,sys_,causes,check): C[k]=(sev,sys_,causes,check)
c('mis','ALTA','Encendido','Bujías gastadas; Bobina de encendido defectuosa; Inyector sucio o dañado; Fuga de vacío; Baja compresión','Cambia de lugar la bobina o bujía del cilindro indicado: si la falla se mueve con ella, esa es la pieza.')
c('mix','MEDIA','Mezcla aire/combustible','Fuga de vacío; Sensor MAF sucio; Baja presión de combustible; Inyectores sucios; Fuga en el escape antes de la sonda','Busca mangueras de vacío sueltas o rotas y revisa los ajustes de combustible en vivo.')
c('air','MEDIA','Medición de aire','Sensor sucio o defectuoso; Filtro de aire tapado; Fuga entre el filtro y el motor; Cableado o conector','Revisa el filtro, los ductos y el conector del sensor.')
c('temp','MEDIA','Temperatura','Sensor defectuoso; Cableado o conector; Bajo nivel de refrigerante','Con el motor frío, compara la temperatura en vivo con la ambiental: deberían parecerse.')
c('hot','ALTA','Refrigeración','Bajo nivel de refrigerante; Termostato trabado; Ventilador o bomba de agua defectuosos; Radiador tapado','Detén el motor y espera a que enfríe antes de abrir el sistema. Luego revisa el nivel.')
c('cool','BAJA','Refrigeración','Termostato abierto o defectuoso; Sensor de temperatura; Bajo nivel de refrigerante','Observa en vivo si el motor llega a su temperatura normal en unos 10-15 minutos.')
c('fan','MEDIA','Refrigeración','Relé o fusible del ventilador; Motor del ventilador; Cableado','Revisa el fusible y si el ventilador funciona al encender el aire acondicionado.')
c('thr','ALTA','Acelerador electrónico','Cuerpo de aceleración sucio; Sensor de posición; Pedal del acelerador; Cableado o conector','Revisa el conector y la limpieza del cuerpo de aceleración. El auto puede limitar la potencia.')
c('o2','BAJA','Sondas de oxígeno','Sonda envejecida; Fuga en el escape; Cableado dañado por calor','Mira el voltaje o lambda de la sonda en vivo con el motor caliente.')
c('o2h','BAJA','Sondas de oxígeno','Calefactor de la sonda quemado; Fusible; Cableado o conector','Revisa el fusible y mide la resistencia del calefactor.')
c('fuel','ALTA','Combustible','Bomba o filtro de combustible; Regulador de presión; Sensor de presión; Cableado','Mide la presión de combustible antes de cambiar piezas.')
c('inj','ALTA','Inyección','Inyector defectuoso; Cableado o conector; Módulo de control','Revisa el conector y mide la resistencia del inyector.')
c('turbo','ALTA','Turbo o supercargador','Manguera de presión suelta; Válvula de control o wastegate; Sensor de presión; Turbo desgastado','Revisa las mangueras e intercooler por fugas.')
c('ign','ALTA','Encendido','Bobina defectuosa; Cableado o conector; Módulo de control','Intercambia la bobina con la de otro cilindro y mira si cambia el código.')
c('knock','MEDIA','Detonación','Combustible de octanaje insuficiente; Sensor de detonación; Cableado','Confirma el octanaje recomendado y revisa el conector del sensor.')
c('pos','ALTA','Sincronización del motor','Sensor de cigüeñal o árbol de levas; Cableado; Cadena o correa de distribución desfasada','Revisa el sensor y su conector. Si hay ruido o tirones, no sigas usando el motor.')
c('vvt','MEDIA','Distribución variable','Aceite bajo, sucio o de viscosidad incorrecta; Válvula de control obstruida; Cadena o actuador desgastado','Revisa primero el nivel y estado del aceite.')
c('egr','MEDIA','Recirculación de gases','Válvula EGR con carbón; Conductos tapados; Sensor de EGR; Cableado','Inspecciona y limpia la válvula EGR si está carbonizada.')
c('air2','BAJA','Aire secundario','Bomba de aire; Válvula o relé; Mangueras dañadas','Revisa el fusible y el relé de la bomba de aire.')
c('cat','MEDIA','Catalizador','Catalizador agotado; Fuga en el escape; Sonda de oxígeno; Fallas de encendido previas','Descarta fugas y fallas de encendido antes de cambiar el catalizador.')
c('evap','BAJA','Vapores de combustible','Tapa del estanque suelta; Válvula de purga o ventilación; Manguera agrietada','Aprieta la tapa del estanque y revisa su sello.')
c('lvl','BAJA','Combustible','Flotador o sensor de nivel; Cableado; Tablero','Compara el nivel en vivo con el del tablero.')
c('exh','MEDIA','Escape','Sensor de presión o temperatura; Conducto obstruido; Cableado','Revisa mangueras y conectores del sensor en el escape.')
c('dpf','MEDIA','Filtro de partículas','Filtro saturado; Muchos trayectos cortos; Sensor de presión diferencial; Inyectores','Consulta en el manual el procedimiento de regeneración antes de cambiar el filtro.')
c('nox','MEDIA','Control de NOx','Líquido de escape (AdBlue/DEF) bajo o de mala calidad; Sensor de NOx; Inyector de urea','Revisa el nivel y la calidad del líquido de escape.')
c('spd','MEDIA','Velocidad y ralentí','Sensor de velocidad; Cableado; Cuerpo de aceleración sucio','Compara la velocidad en vivo con la real.')
c('oil','ALTA','Lubricación','Bajo nivel de aceite; Sensor o interruptor de presión; Bomba de aceite','Detén el motor y revisa el nivel de aceite de inmediato.')
c('elec','MEDIA','Sistema eléctrico','Batería débil; Alternador; Bornes sulfatados o masa deficiente','Mide la batería: cerca de 12,6 V en reposo y unos 13,5-14,7 V con el motor encendido.')
c('ecu','ALTA','Módulo de control','Voltaje inestable; Falla interna del módulo; Programación incompleta','Revisa la batería, los fusibles y las masas antes de culpar al módulo.')
c('imm','ALTA','Inmovilizador','Llave no reconocida; Batería de la llave; Antena o módulo','Prueba con la otra llave original.')
c('brk','MEDIA','Interruptores y mandos','Interruptor defectuoso o desajustado; Fusible; Cableado','Comprueba si las luces de freno funcionan bien.')
c('ac','BAJA','Climatización','Baja carga de refrigerante; Sensor de presión; Relé del compresor','Revisa el relé y la carga del sistema.')
c('trans','ALTA','Transmisión','Nivel o estado del aceite de transmisión; Solenoide; Desgaste interno; Cableado','Revisa el nivel y estado del aceite de transmisión según el manual.')
c('sol','MEDIA','Transmisión','Solenoide defectuoso; Aceite sucio; Cuerpo de válvulas; Cableado','Revisa el aceite y los conectores de la transmisión.')
c('hyb','ALTA','Sistema híbrido o eléctrico','Módulo de batería; Inversor; Aislamiento o cableado de alto voltaje','Alto voltaje: no lo intervengas. Llévalo a un taller certificado.')
c('abs','ALTA','Frenos y estabilidad','Sensor de rueda sucio o dañado; Cableado; Módulo ABS','Revisa el sensor y su cable en la rueda indicada.')
c('glow','MEDIA','Precalentamiento diésel','Bujía de precalentamiento quemada; Relé o fusible; Cableado','Mide la resistencia de cada bujía de precalentamiento.')
c('rev','ALTA','Motor','Reducción a una marcha demasiado baja; Falla del acelerador; Problema de transmisión','Revisa el nivel de aceite y si hay ruidos nuevos antes de volver a exigir el motor.')
c('run','MEDIA','Admisión variable','Mariposas de admisión con carbón o rotas; Actuador; Mangueras de vacío','Revisa el movimiento del actuador y las mangueras de vacío del múltiple.')
c('net','MEDIA','Red de comunicación','Batería baja; Fusible del módulo; Cableado de la red; Módulo sin alimentación','Carga la batería, borra el código y mira si vuelve.')
D={}
def d(code,t,k): D[code]=(t,k)
def five(base,name,k):   # circuito, rango, bajo, alto, intermitente
    for i,s in enumerate(['falla en el circuito','valor fuera de rango','señal baja','señal alta','señal intermitente']):
        d('P%04X'%(int(base,16)+i),f'{name}: {s}',k)
five('0095','Sensor de temperatura de admisión 2','temp'); five('0100','Sensor de flujo de aire (MAF)','air'); five('0105','Sensor de presión del múltiple (MAP)','air')
five('0110','Sensor de temperatura de admisión','temp'); five('0115','Sensor de temperatura del refrigerante','temp'); five('0120','Sensor de posición del acelerador A','thr')
five('0220','Sensor de posición del acelerador B','thr'); five('0180','Sensor de temperatura de combustible A','temp'); five('0190','Sensor de presión del riel de combustible','fuel')
five('0195','Sensor de temperatura del aceite','temp'); five('0235','Sensor de presión de turbo A','turbo'); five('0335','Sensor de posición del cigüeñal A','pos')
five('0340','Sensor del árbol de levas (banco 1)','pos'); five('0345','Sensor del árbol de levas (banco 2)','pos'); five('0325','Sensor de detonación 1','knock'); five('0330','Sensor de detonación 2','knock')
five('0460','Sensor de nivel de combustible','lvl'); five('0470','Sensor de presión del escape','exh'); five('0520','Sensor de presión de aceite','oil')
five('0530','Sensor de presión del aire acondicionado','ac'); five('0705','Sensor de rango de la transmisión (PRNDL)','trans'); five('0710','Sensor de temperatura del aceite de transmisión','trans')
five('0715','Sensor de velocidad de entrada (turbina)','trans'); five('0720','Sensor de velocidad de salida','trans')
five('0365','Sensor B del árbol de levas (banco 1)','pos'); five('0390','Sensor B del árbol de levas (banco 2)','pos'); five('0385','Sensor de posición del cigüeñal B','pos')
five('0450','Sensor de presión del sistema EVAP','evap'); five('0500','Sensor de velocidad del vehículo','spd')
del D['P0504']
d('P0504','Interruptor de freno: señales A y B no coinciden','brk')
for b,base in((1,130),(2,150)):
    for s in range(3):
        n=base+s*6; nm=f'Sonda de oxígeno (banco {b}, sensor {s+1})'
        for i,x in enumerate(['falla en el circuito','voltaje bajo','voltaje alto','respuesta lenta','sin actividad']): d('P%04d'%(n+i),f'{nm}: {x}','o2')
        d('P%04d'%(n+5),f'{nm}: falla del calefactor','o2h')
for i,(n) in enumerate([(1,1),(1,2),(1,3),(2,1),(2,2),(2,3)]):
    base={ (1,1):0x31,(1,2):0x37,(1,3):0x43,(2,1):0x51,(2,2):0x57,(2,3):0x63}[n]
    if n==(1,1): d('P0030','Calefactor de sonda (banco 1, sensor 1): circuito de control','o2h')
    for j,x in enumerate(['señal baja','señal alta']): d('P%04X'%(base+j),f'Calefactor de sonda (banco {n[0]}, sensor {n[1]}): {x}','o2h')
for co,b,s in(('P0036',1,2),('P0042',1,3),('P0050',2,1),('P0056',2,2),('P0062',2,3)): d(co,f'Calefactor de sonda (banco {b}, sensor {s}): circuito de control','o2h')
for i in range(1,13):
    d(f'P02{i:02d}',f'Inyector del cilindro {i}: falla en el circuito','inj'); d(f'P03{i:02d}',f'Falla de encendido en el cilindro {i}','mis')
    d('P%04d'%(350+i),f'Bobina de encendido {chr(64+i)}: falla en el circuito','ign')
    b=261+(i-1)*3
    d(f'P0{b}',f'Inyector del cilindro {i}: señal baja','inj'); d(f'P0{b+1}',f'Inyector del cilindro {i}: señal alta','inj'); d(f'P0{b+2}',f'Cilindro {i}: aporte de potencia insuficiente','inj')
X='''P0010|Control de distribución variable, admisión (banco 1): circuito|vvt
P0011|Distribución variable, admisión (banco 1): demasiado adelantada|vvt
P0012|Distribución variable, admisión (banco 1): demasiado atrasada|vvt
P0013|Control de distribución variable, escape (banco 1): circuito|vvt
P0014|Distribución variable, escape (banco 1): demasiado adelantada|vvt
P0015|Distribución variable, escape (banco 1): demasiado atrasada|vvt
P0016|Cigüeñal y árbol de levas desfasados (banco 1, sensor A)|pos
P0017|Cigüeñal y árbol de levas desfasados (banco 1, sensor B)|pos
P0018|Cigüeñal y árbol de levas desfasados (banco 2, sensor A)|pos
P0019|Cigüeñal y árbol de levas desfasados (banco 2, sensor B)|pos
P0020|Control de distribución variable, admisión (banco 2): circuito|vvt
P0021|Distribución variable, admisión (banco 2): demasiado adelantada|vvt
P0022|Distribución variable, admisión (banco 2): demasiado atrasada|vvt
P0023|Control de distribución variable, escape (banco 2): circuito|vvt
P0024|Distribución variable, escape (banco 2): demasiado adelantada|vvt
P0025|Distribución variable, escape (banco 2): demasiado atrasada|vvt
P0068|Presión del múltiple o flujo de aire no coincide con el acelerador|air
P0087|Presión del riel de combustible demasiado baja|fuel
P0088|Presión del riel de combustible demasiado alta|fuel
P0089|Regulador de presión de combustible: rendimiento|fuel
P0090|Regulador de presión de combustible: circuito de control|fuel
P0091|Regulador de presión de combustible: señal baja|fuel
P0092|Regulador de presión de combustible: señal alta|fuel
P0093|Fuga grande detectada en el sistema de combustible|fuel
P0125|El refrigerante no alcanza la temperatura para el control de mezcla|cool
P0126|Temperatura del refrigerante insuficiente para operación estable|cool
P0127|Temperatura del aire de admisión demasiado alta|temp
P0128|El refrigerante no alcanza la temperatura del termostato|cool
P0170|Ajuste de combustible (banco 1): falla|mix
P0171|Mezcla pobre (banco 1)|mix
P0172|Mezcla rica (banco 1)|mix
P0173|Ajuste de combustible (banco 2): falla|mix
P0174|Mezcla pobre (banco 2)|mix
P0175|Mezcla rica (banco 2)|mix
P0200|Circuito de inyectores: falla|inj
P0217|Motor sobrecalentado|hot
P0218|Transmisión sobrecalentada|trans
P0219|Motor sobrerrevolucionado|rev
P0230|Bomba de combustible: circuito primario|fuel
P0231|Bomba de combustible: circuito secundario bajo|fuel
P0232|Bomba de combustible: circuito secundario alto|fuel
P0234|Exceso de presión del turbo|turbo
P0243|Válvula wastegate A: circuito|turbo
P0244|Válvula wastegate A: rendimiento|turbo
P0245|Válvula wastegate A: señal baja|turbo
P0246|Válvula wastegate A: señal alta|turbo
P0299|Presión del turbo insuficiente|turbo
P0300|Fallas de encendido en varios cilindros|mis
P0313|Falla de encendido con poco combustible|mis
P0316|Falla de encendido durante el arranque|mis
P0320|Señal de velocidad del motor: falla|pos
P0321|Señal de velocidad del motor: fuera de rango|pos
P0322|Sin señal de velocidad del motor|pos
P0350|Bobina de encendido: circuito primario o secundario|ign
P0380|Bujías de precalentamiento: circuito A|glow
P0400|Flujo de EGR: falla|egr
P0401|Flujo de EGR insuficiente|egr
P0402|Flujo de EGR excesivo|egr
P0403|Control de EGR: circuito|egr
P0404|Control de EGR: rendimiento|egr
P0405|Sensor A de EGR: señal baja|egr
P0406|Sensor A de EGR: señal alta|egr
P0407|Sensor B de EGR: señal baja|egr
P0408|Sensor B de EGR: señal alta|egr
P0409|Sensor A de EGR: circuito|egr
P0410|Sistema de aire secundario: falla|air2
P0411|Aire secundario: flujo incorrecto|air2
P0412|Válvula A de aire secundario: circuito|air2
P0418|Relé A de aire secundario: circuito|air2
P0420|Catalizador con eficiencia baja (banco 1)|cat
P0421|Precatalizador con eficiencia baja (banco 1)|cat
P0422|Catalizador principal con eficiencia baja (banco 1)|cat
P0430|Catalizador con eficiencia baja (banco 2)|cat
P0431|Precatalizador con eficiencia baja (banco 2)|cat
P0432|Catalizador principal con eficiencia baja (banco 2)|cat
P0440|Sistema de vapores de combustible (EVAP): falla|evap
P0441|EVAP: flujo de purga incorrecto|evap
P0442|EVAP: fuga pequeña|evap
P0443|EVAP: circuito de la válvula de purga|evap
P0444|EVAP: válvula de purga, circuito abierto|evap
P0445|EVAP: válvula de purga, cortocircuito|evap
P0446|EVAP: circuito de ventilación|evap
P0447|EVAP: ventilación, circuito abierto|evap
P0448|EVAP: ventilación, cortocircuito|evap
P0449|EVAP: válvula de ventilación, circuito|evap
P0455|EVAP: fuga grande|evap
P0456|EVAP: fuga muy pequeña|evap
P0457|EVAP: fuga, tapa del estanque suelta|evap
P0458|EVAP: válvula de purga, señal baja|evap
P0459|EVAP: válvula de purga, señal alta|evap
P0480|Ventilador de refrigeración 1: circuito|fan
P0481|Ventilador de refrigeración 2: circuito|fan
P0482|Ventilador de refrigeración 3: circuito|fan
P0483|Ventilador de refrigeración: funcionamiento incorrecto|fan
P0505|Control de ralentí: falla|spd
P0506|Ralentí más bajo de lo esperado|spd
P0507|Ralentí más alto de lo esperado|spd
P0508|Control de ralentí: señal baja|spd
P0509|Control de ralentí: señal alta|spd
P0513|Llave del inmovilizador incorrecta|imm
P0560|Voltaje del sistema: falla|elec
P0561|Voltaje del sistema inestable|elec
P0562|Voltaje del sistema bajo|elec
P0563|Voltaje del sistema alto|elec
P0571|Interruptor de freno A: circuito|brk
P0600|Comunicación interna: falla|ecu
P0601|Módulo de control: error de memoria|ecu
P0602|Módulo de control sin programar|ecu
P0603|Módulo de control: error de memoria permanente (KAM)|ecu
P0604|Módulo de control: error de memoria RAM|ecu
P0605|Módulo de control: error de memoria ROM|ecu
P0606|Módulo de control: falla del procesador|ecu
P0607|Módulo de control: rendimiento|ecu
P0615|Relé de arranque: circuito|elec
P0616|Relé de arranque: señal baja|elec
P0617|Relé de arranque: señal alta|elec
P0620|Control del alternador: circuito|elec
P0621|Luz del alternador: circuito|elec
P0622|Control de campo del alternador: circuito|elec
P0627|Bomba de combustible A: circuito abierto|fuel
P0628|Bomba de combustible A: señal baja|fuel
P0629|Bomba de combustible A: señal alta|fuel
P0633|Llave no programada en el módulo del motor|imm
P0638|Actuador del acelerador (banco 1): rendimiento|thr
P0641|Voltaje de referencia A: circuito abierto|elec
P0642|Voltaje de referencia A: bajo|elec
P0643|Voltaje de referencia A: alto|elec
P0651|Voltaje de referencia B: circuito abierto|elec
P0652|Voltaje de referencia B: bajo|elec
P0653|Voltaje de referencia B: alto|elec
P0685|Relé principal del módulo de control: circuito abierto|elec
P0700|Falla general del control de transmisión|trans
P0701|Control de transmisión: rendimiento|trans
P0702|Control de transmisión: falla eléctrica|trans
P0703|Interruptor de freno B: circuito|brk
P0704|Interruptor del embrague: circuito|brk
P0725|Señal de velocidad del motor hacia la transmisión: circuito|trans
P0730|Relación de marcha incorrecta|trans
P0731|Relación incorrecta en 1.ª marcha|trans
P0732|Relación incorrecta en 2.ª marcha|trans
P0733|Relación incorrecta en 3.ª marcha|trans
P0734|Relación incorrecta en 4.ª marcha|trans
P0735|Relación incorrecta en 5.ª marcha|trans
P0736|Relación incorrecta en reversa|trans
P0740|Embrague del convertidor: circuito|sol
P0741|Embrague del convertidor: no acopla|sol
P0742|Embrague del convertidor: queda acoplado|sol
P0743|Embrague del convertidor: falla eléctrica|sol
P0744|Embrague del convertidor: intermitente|sol
P0745|Solenoide A de presión: falla|sol
P0746|Solenoide A de presión: no actúa|sol
P0747|Solenoide A de presión: queda activado|sol
P0748|Solenoide A de presión: falla eléctrica|sol
P0776|Solenoide B de presión: no actúa|sol
P0777|Solenoide B de presión: queda activado|sol
P0778|Solenoide B de presión: falla eléctrica|sol
P0868|Presión del aceite de transmisión baja|trans
P0A0F|El motor no logró arrancar (híbrido)|hyb
P0A80|Reemplazar conjunto de batería híbrida|hyb
P0A7F|Batería híbrida deteriorada|hyb
P0A94|Convertidor de voltaje (DC/DC): rendimiento|hyb
P0AA6|Pérdida de aislamiento en el sistema de alto voltaje|hyb
P2002|Filtro de partículas: eficiencia baja (banco 1)|dpf
P2004|Control de mariposas de admisión trabado abierto (banco 1)|run
P2006|Control de mariposas de admisión trabado cerrado (banco 1)|run
P2015|Sensor de mariposas de admisión: fuera de rango (banco 1)|run
P2096|Mezcla pobre después del catalizador (banco 1)|mix
P2097|Mezcla rica después del catalizador (banco 1)|mix
P2098|Mezcla pobre después del catalizador (banco 2)|mix
P2099|Mezcla rica después del catalizador (banco 2)|mix
P2100|Motor del acelerador: circuito abierto|thr
P2101|Motor del acelerador: rendimiento|thr
P2102|Motor del acelerador: señal baja|thr
P2103|Motor del acelerador: señal alta|thr
P2106|Acelerador electrónico: potencia limitada por seguridad|thr
P2110|Acelerador electrónico: revoluciones limitadas|thr
P2111|Acelerador electrónico: trabado abierto|thr
P2112|Acelerador electrónico: trabado cerrado|thr
P2118|Motor del acelerador: corriente fuera de rango|thr
P2119|Cuerpo de aceleración: rendimiento|thr
P2122|Sensor D del pedal: señal baja|thr
P2123|Sensor D del pedal: señal alta|thr
P2127|Sensor E del pedal: señal baja|thr
P2128|Sensor E del pedal: señal alta|thr
P2135|Sensores A y B del acelerador no coinciden|thr
P2138|Sensores D y E del pedal no coinciden|thr
P2177|Mezcla pobre fuera de ralentí (banco 1)|mix
P2178|Mezcla rica fuera de ralentí (banco 1)|mix
P2187|Mezcla pobre en ralentí (banco 1)|mix
P2188|Mezcla rica en ralentí (banco 1)|mix
P2195|Sonda pegada en mezcla pobre (banco 1, sensor 1)|o2
P2196|Sonda pegada en mezcla rica (banco 1, sensor 1)|o2
P2197|Sonda pegada en mezcla pobre (banco 2, sensor 1)|o2
P2198|Sonda pegada en mezcla rica (banco 2, sensor 1)|o2
P2270|Sonda pegada en mezcla pobre (banco 1, sensor 2)|o2
P2271|Sonda pegada en mezcla rica (banco 1, sensor 2)|o2
P2200|Sensor de NOx (banco 1): circuito|nox
P20EE|Catalizador SCR de NOx: eficiencia baja (banco 1)|nox
P203F|Nivel de líquido de escape demasiado bajo|nox
P207F|Calidad del líquido de escape: incorrecta|nox
P2263|Turbo: rendimiento del sistema de presión|turbo
P2452|Sensor de presión del filtro de partículas: circuito|dpf
P2453|Sensor de presión del filtro de partículas: fuera de rango|dpf
P2458|Regeneración del filtro de partículas: duración|dpf
P2463|Filtro de partículas: exceso de hollín|dpf
P242F|Filtro de partículas: exceso de ceniza|dpf
P2503|Voltaje de carga bajo|elec
P2610|Temporizador interno del motor apagado|ecu
C0035|Sensor de velocidad, rueda delantera izquierda|abs
C0040|Sensor de velocidad, rueda delantera derecha|abs
C0045|Sensor de velocidad, rueda trasera izquierda|abs
C0050|Sensor de velocidad, rueda trasera derecha|abs
U0001|Red CAN de alta velocidad: falla|net
U0073|Red de comunicación A desactivada|net
U0100|Sin comunicación con el módulo del motor|net
U0101|Sin comunicación con el módulo de la transmisión|net
U0121|Sin comunicación con el módulo ABS|net
U0126|Sin comunicación con el sensor de ángulo de dirección|net
U0131|Sin comunicación con la dirección asistida|net
U0140|Sin comunicación con el módulo de carrocería|net
U0151|Sin comunicación con el módulo de airbag|net
U0155|Sin comunicación con el tablero|net
U0401|Datos no válidos del módulo del motor|net
U0402|Datos no válidos del módulo de la transmisión|net'''
for l in X.split('\n'): d(*l.split('|'))
assert all(v[1] in C for v in D.values())
open(out+'/dtc_es.tsv','w').write(''.join(f'{k}\t{t}\t{c_}\n' for k,(t,c_) in sorted(D.items())))
open(out+'/dtc_cat.tsv','w').write(''.join('\t'.join((k,)+v)+'\n' for k,v in C.items()))
print(len(D))
