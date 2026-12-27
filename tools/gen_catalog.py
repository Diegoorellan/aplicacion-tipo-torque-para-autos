"""Genera core/src/main/resources/catalogo_cl.tsv desde la nómina de vehículos homologados del 3CV
(Subsecretaría de Transportes de Chile). Uso: pip install xlrd; python tools/gen_catalog.py nomina.xls
Fuente: https://www.subtrans.gob.cl/3cv/homologacion-de-vehiculos-livianos-medianos-y-motocicletas/"""
import datetime, pathlib, re, sys
import xlrd

# columna de cada dato según el período de la planilla; se comprueba contra los encabezados
BASE = dict(make=2, name=3, tr=4, en=5, disp=10, body=11, cert=13, date=14)
SHEETS = {
    "2013 - 2026": (0, dict(norm=34, co2=36, city=37, road=38, mix=39, dco2=48, dcity=49, droad=50, dmix=51, pco2=44, pmix=45, pkwh=46, ekm=41, wco2=57, wcity=58, wroad=61, wmix=62, kw=88, kwe=89, kwe2=90, gvw=93, mom=94, wb=95, width=96, bat=101, kwh=103, ac=104, dc=105)),
    "2008 - 2012": (0, dict(norm=32, co2=34, city=35, road=36, mix=37, dco2=39, dcity=40, droad=41, dmix=42, kw=48, kwe=49, kwe2=50, gvw=53, wb=54, width=55)),
    "2003 - 2007": (0, dict(norm=34, co2=36, city=37, road=38, mix=39, kw=41, kwe=42, kwe2=43, gvw=46, wb=47, width=48)),
    "1997-2002": (-1, dict(norm=30, co2=32, city=33, road=34, mix=35, kw=37, kwe=38, kwe2=39, gvw=42, wb=43, width=44)),
}
HEAD = dict(make="Marca", name="Modelo", disp="Cilindrada", date="Fecha", norm="NORMA EMISIONES", co2="Emisiones de CO2", city="Rendimiento", kw="Potencia", gvw="P.B.V.", mom="M.O.M.", wb="Distancia entre ejes", width="Ancho", bat="Tipo de Bater", kwh="Capacidad", wco2="CO2 combinado")
MAKES = {"M. Benz": "Mercedes-Benz", "Citroen": "Citroën", "Ram": "RAM", "LEAPMOTOR": "Leapmotor", "Baw": "BAW", "R. Samsung": "Renault Samsung", "Samsung": "Renault Samsung", "Ssangyong": "SsangYong", "Exeed Born For More": "Exeed", "Lynk Co": "Lynk & Co", "Jac": "JAC", "Gac": "GAC", "Gac Gonow": "GAC Gonow", "Faw": "FAW", "Baic": "BAIC", "Uaz": "UAZ"}
LIMITS = dict(disp=(.5, 9), kw=(15, 1300), kwe=(3, 1300), kwe2=(3, 1300), gvw=(600, 7000), mom=(500, 5000), wb=(1500, 5000), width=(1300, 2600), co2=(1, 700), wco2=(1, 700), dco2=(1, 700), pco2=(1, 400), city=(2, 60), road=(2, 60), mix=(2, 60), wcity=(2, 60), wroad=(2, 60), wmix=(2, 60), dcity=(2, 60), droad=(2, 60), dmix=(2, 60), pmix=(2, 200), pkwh=(1, 15), ekm=(1, 15), kwh=(.2, 250))
OUT = "make name year month disp tr en body kw kwe norm cycle co2 city road mix kwhkm gvw mom wb width kwh plugs".split()


def num(v, key):
    try: x = float(str(v).strip().replace(",", "."))
    except ValueError: return ""
    lo, hi = LIMITS[key]
    return ("%.2f" % x).rstrip("0").rstrip(".") if lo <= x <= hi else ""


def text(v): return re.sub(r"\s+", " ", str(v)).strip().strip("-").strip()


def main(path):
    book = xlrd.open_workbook(path, on_demand=True); rows = set(); seen = dropped = 0
    for key, (off, cols) in SHEETS.items():
        s = next(book.sheet_by_name(n) for n in book.sheet_names() if n.strip().endswith(key))
        c = {k: v + off for k, v in BASE.items()} | cols
        for k, h in HEAD.items():
            if k in c: assert h in str(s.cell_value(1, c[k])), (key, k, s.cell_value(1, c[k]))
        dates = {}
        for i in range(4, s.nrows):
            r = s.row_values(i); g = lambda k: r[c[k]] if k in c else ""
            if isinstance(g("date"), float) and g("date") > 30000: dates.setdefault(text(g("cert")), g("date"))
        for i in range(4, s.nrows):
            r = s.row_values(i); g = lambda k: r[c[k]] if k in c else ""; n = lambda k: num(g(k), k)
            make, name = text(g("make")), text(g("name"))
            if not make or not name: continue
            make = MAKES.get(make, make); name = re.sub(r"^" + re.escape(make) + r"\s+(?=\S)", "", name, flags=re.I)
            seen += 1
            when = g("date") if isinstance(g("date"), float) and g("date") > 30000 else dates.get(text(g("cert")))
            d = datetime.date(1899, 12, 30) + datetime.timedelta(int(when)) if when else None
            en = text(g("en")); plug = "PHEV" in en or "REEV" in en or "recarga exterior" in en
            if "BEV" in en: cyc, u = "E", ("", "", "", "", n("ekm"))
            elif plug: cyc, u = "P", (n("pco2"), "", "", n("pmix"), n("pkwh"))
            elif n("wmix"): cyc, u = "W", (n("wco2"), n("wcity"), n("wroad"), n("wmix"), "")
            elif n("dmix"): cyc, u = "D", (n("dco2"), n("dcity"), n("droad"), n("dmix"), "")
            else: cyc, u = "N", (n("co2"), n("city"), n("road"), n("mix"), "")
            if u[1] and u[2] and u[3] and not min(float(u[1]), float(u[2])) * .97 <= float(u[3]) <= max(float(u[1]), float(u[2])) * 1.03:
                u = (u[0], "", "", "", ""); dropped += 1   # errores de tipeo de la planilla: mejor sin dato
            if not any(u): cyc = ""
            tr = "M" if text(g("tr")) == "M" else "CVT" if "CVT" in text(g("tr")) else "DCT" if "DCT" in text(g("tr")) else "A"
            body = text(g("body")); body = "" if body == "N/A" else body
            plugs = " / ".join(x for x in (text(g("ac")), text(g("dc"))) if x and x != "N/A") if plug or "BEV" in en else ""
            rows.add("\t".join([make, name, str(d.year) if d else "", str(d.month) if d else "", "" if "BEV" in en else n("disp"), tr, en, body, n("kw"), " + ".join(x for x in (n("kwe"), n("kwe2")) if x),
                text(g("norm")), cyc, *u, n("gvw"), n("mom"), n("wb"), n("width"), n("kwh"), plugs]))
    out = pathlib.Path(__file__).parent.parent / "core/src/main/resources/catalogo_cl.tsv"
    out.write_text("#" + "\t".join(OUT) + "\n" + "\n".join(sorted(rows)) + "\n", encoding="utf-8")
    print(seen, "filas leídas;", len(rows), "distintas;", dropped, "con rendimiento incoherente;", out.stat().st_size, "bytes")


main(sys.argv[1])
