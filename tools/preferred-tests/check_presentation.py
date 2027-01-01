"""Check Android row wiring; --source-only skips the standalone JVM presenter test."""
from pathlib import Path
import argparse, os, re, subprocess, tempfile, xml.etree.ElementTree as ET
root = Path(__file__).resolve().parents[2]
parser = argparse.ArgumentParser(description=__doc__)
parser.add_argument('--source-only', action='store_true')
if not parser.parse_args().source_only:
    home = Path.home()
    java = home/'tools/jdk-17.0.20.1+1/bin/java.exe'
    lib = next((home/'.gradle/wrapper/dists').glob('gradle-8.10.2-bin/*/gradle-8.10.2/lib'))
    cp = os.pathsep.join(str(p) for p in lib.glob('*.jar') if p.name.startswith(('kotlin-', 'trove4j-', 'annotations-')))
    stdlib = next(lib.glob('kotlin-stdlib-*.jar'))
    with tempfile.TemporaryDirectory(prefix='preferred-ui-') as d:
        out = str(Path(d)/'classes')
        subprocess.run([str(java), '-cp', cp, 'org.jetbrains.kotlin.cli.jvm.K2JVMCompiler', '-no-stdlib', '-no-reflect', '-classpath', str(stdlib), '-d', out, str(root/'app/src/main/java/io/nekohasekai/sagernet/ui/PreferredMemberPresentation.kt'), str(Path(__file__).with_name('PreferredPresentationTest.kt'))], check=True)
        subprocess.run([str(java), '-cp', out+os.pathsep+str(stdlib), 'io.nekohasekai.sagernet.ui.PreferredPresentationTestKt'], check=True)
f = (root/'app/src/main/java/io/nekohasekai/sagernet/ui/PreferredGroupFragment.kt').read_text(encoding='utf8')
c = (root/'app/src/main/java/io/nekohasekai/sagernet/ui/ConfigurationFragment.kt').read_text(encoding='utf8')
s = (root/'app/src/main/java/io/nekohasekai/sagernet/database/PreferredGroupStore.kt').read_text(encoding='utf8')
assert 'LayoutProfileBinding.inflate(' in f and 'NodeCard(binding, grid)' in f
assert 'displayAddress()' not in f and 'Button(' not in f and 'node.error' not in f
assert 'preferredTestResults.numericLabel(it.id, it.status, it.ping)' in f
assert 'PreferredGroupStore.rows(groupId)' in f
assert 'getById(id)' in s and 'rows[it.id] = it' in s
assert 'selectPreferredGroup(group.id)' in c and 'confirmDashboardGroupDeletion(group, position)' in c
assert 'fun selectPreferredGroup(groupId: Long)' in c
assert 'preferredRuntimeLabel(' in c
runtime = (root/'app/src/main/java/io/nekohasekai/sagernet/ui/PreferredRuntimeSelection.kt').read_text(encoding='utf8')
assert 'getPreferredSelection(profileId)' in runtime and '待选择' in runtime
assert 'recent_tcp_success' in runtime and 'UDP 独立选择' in runtime


def view_id(element):
    return element.get('{http://schemas.android.com/apk/res/android}id', '').split('/')[-1]


res = root/'app/src/main/res'
layout = ET.parse(res/'layout/layout_profile.xml')
menu = ET.parse(res/'menu/double_column_item_menu.xml')
ids = {view_id(e) for e in layout.iter()} | {view_id(e) for e in menu.iter()}
assert set(re.findall(r'R\.id\.(\w+)', f)) <= ids
assert {'profile_source_group', 'a_node_delay', 'profile_speedometer'} <= ids
# C extracts only the display flag. The name and the diagnostic controls remain siblings.
card = (root/'app/src/main/java/io/nekohasekai/sagernet/ui/NodeCard.kt').read_text(encoding='utf8')
assert {'a_node_flag', 'a_node_reading', 'profile_name'} <= ids
assert 'a_node_mark' not in ids
assert 'card.isSelected = selected' in card and 'R.color.a_node_selected' in card
name = next(e for e in layout.iter() if view_id(e) == 'profile_name')
assert name.get('{http://schemas.android.com/apk/res-auto}layout_constraintEnd_toStartOf') == '@id/a_node_actions'
assert 'profileName.contentDescription = title' in card and 'aNodeFlag.flag = flag' in card
container = next(e for e in layout.iter() if view_id(e) == 'container')
assert {'a_node_flag', 'profile_name', 'a_node_actions'} <= {view_id(e) for e in container}
probe = next(e for e in layout.iter() if view_id(e) == 'a_node_delay')
assert {'a_node_reading', 'a_node_pulse', 'a_node_progress'} <= {view_id(e) for e in probe}
assert 'aNodeDelay.isEnabled = diagnostics.latencyEnabled && !pending' in card
assert 'nodeLatencyTickets.putIfAbsent(profile.id, ticket)' in c
assert 'nodeActionsLocked(' in c and 'nodeActionsLocked(' in f
assert ids.isdisjoint({'profile_leaf', 'action_ip_quality'}), 'duplicate IP check'
assert 'action_speed_test' in {view_id(e) for e in menu.iter()}, 'missing double-column speed test'
for source, button in ((c, 'binding.doubleColumnMenu'), (f, 'holder.menu')):
    assert 'R.id.action_speed_test ->' in source
    assert button + '.setOnLongClickListener' in source
actions = next(e for e in layout.iter() if view_id(e) == 'a_node_actions')
controls = [view_id(e) for e in actions]
assert controls.index('profile_speedometer') + 1 == controls.index('a_node_delay')
assert 'dashboard_purity' in {view_id(e) for e in ET.parse(res/'layout/layout_group_list.xml').iter()}
assert 'ui.dashboardPurity.setOnClickListener' in c and 'showIPQualityForProfile' not in f
print('PASS: shared actions, adjacent bandwidth and latency controls, dashboard IP check, source-ID reuse and selection fallback')
