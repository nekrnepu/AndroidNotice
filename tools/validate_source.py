from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

ROOT = Path(__file__).resolve().parents[1]
RES = ROOT / "app" / "src" / "main" / "res"
MAIN = ROOT / "app" / "src" / "main"
errors = []
xml_files = list(RES.rglob("*.xml")) + [MAIN / "AndroidManifest.xml"]
for path in xml_files:
    try:
        ET.parse(path)
    except ET.ParseError as exc:
        errors.append(f"XML {path.relative_to(ROOT)}: {exc}")

ids = set()
values = {"string": set(), "color": set(), "style": set()}
for path in RES.rglob("*.xml"):
    text = path.read_text(encoding="utf-8")
    ids.update(re.findall(r"@\+id/([A-Za-z0-9_]+)", text))
for path in (RES / "values").glob("*.xml"):
    root = ET.parse(path).getroot()
    for child in root:
        if child.tag in values and child.get("name"):
            values[child.tag].add(child.get("name"))

resources = {"id": ids, **values}
for kind in ("layout", "drawable", "menu", "xml"):
    directory = RES / kind
    resources[kind] = {p.stem for p in directory.glob("*.xml")} if directory.exists() else set()

reference_pattern = re.compile(r"(?<!android:)@([a-z]+)/([A-Za-z0-9_.]+)")
for path in xml_files:
    text = path.read_text(encoding="utf-8")
    for kind, name in reference_pattern.findall(text):
        library_style = kind == "style" and name.startswith("Widget.Material3.")
        if kind in resources and name not in resources[kind] and not library_style:
            errors.append(f"Missing @{kind}/{name} referenced by {path.relative_to(ROOT)}")

kotlin_files = list((MAIN / "java").rglob("*.kt"))
for path in kotlin_files:
    text = path.read_text(encoding="utf-8")
    for kind, name in re.findall(r"R\.(id|layout|drawable|menu|color|string)\.([A-Za-z0-9_]+)", text):
        if name not in resources[kind]:
            errors.append(f"Missing R.{kind}.{name} referenced by {path.relative_to(ROOT)}")

bindings = {
    "ActivityMainBinding": "activity_main",
    "ItemTaskBinding": "item_task",
    "ItemKindHeaderBinding": "item_kind_header",
    "ItemCourseHeaderBinding": "item_course_header",
    "ActivityLoginBinding": "activity_login",
    "ActivityCourseSyncBinding": "activity_course_sync",
    "ItemCourseSyncBinding": "item_course_sync",
    "ActivitySettingsBinding": "activity_settings",
    "ActivityUpdateBinding": "activity_update",
    "DialogAddTaskBinding": "dialog_add_task",
}
def camel(value):
    return re.sub(r"_([a-z0-9])", lambda m: m.group(1).upper(), value)

for path in kotlin_files:
    text = path.read_text(encoding="utf-8")
    for binding, layout in bindings.items():
        if binding not in text:
            continue
        layout_ids = set(re.findall(r"@\+id/([A-Za-z0-9_]+)", (RES / "layout" / f"{layout}.xml").read_text(encoding="utf-8")))
        variables = set(re.findall(rf"\b(?:val|var)\s+([A-Za-z][A-Za-z0-9]*)\s*:\s*{binding}\b", text))
        for variable in variables:
            properties = set(re.findall(rf"\b{variable}\.([A-Za-z][A-Za-z0-9]*)", text)) - {"root", "inflate"}
            for prop in properties:
                if prop == "isInitialized" or prop[0].isupper():
                    continue
                if prop not in {camel(item) for item in layout_ids}:
                    errors.append(f"{path.name}: {variable}.{prop} is not an id in {layout}.xml")

manifest = ET.parse(MAIN / "AndroidManifest.xml").getroot()
android = "{http://schemas.android.com/apk/res/android}"
package_root = MAIN / "java" / "com" / "studydue" / "notice"
for element in manifest.findall("./application/*"):
    name = element.get(android + "name")
    if name and name.startswith("."):
        target = package_root / (name[1:].replace(".", "/") + ".kt")
        if not target.exists():
            errors.append(f"Manifest class missing: {name}")

for required in ("gradlew", "gradlew.bat", "gradle/wrapper/gradle-wrapper.jar", "app/src/test/java/com/studydue/notice/ChaoxingParserTest.kt"):
    if not (ROOT / required).exists():
        errors.append(f"Required project file missing: {required}")

if errors:
    print("STATIC_CHECK_FAILED")
    print("\n".join(errors))
    sys.exit(1)
print(f"STATIC_CHECK_OK: {len(xml_files)} XML files, {len(kotlin_files)} Kotlin files, resources and ViewBinding IDs consistent")
