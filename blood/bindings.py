"""Generate typed JDK foreign calls and the Blood export list for this build only."""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parent
TYPES = {
    'f64': ('double', 'JAVA_DOUBLE'), 'f32': ('float', 'JAVA_FLOAT'),
    'i32': ('int', 'JAVA_INT'), 'i64': ('long', 'JAVA_LONG'),
    'bool': ('boolean', 'JAVA_BOOLEAN'),
}
SIGNATURE = re.compile(r'^pub\s+fn\s+(\w+)\s*\(([^)]*)\)\s*->\s*(\w+)\s*\{', re.M)
PARAM = re.compile(r'(mut\s+)?\w+\s*:\s*(\[)?(\w+)(?(2)\])')
OPCODE = re.compile(r'^priv const (\w+_op_\w+): i32 = (\d+)$', re.M)


def binding(name, params, result, group):
    java_type, native_type = TYPES[result]
    declarations, layouts, args, data, reads, sizes = [], [], [], [], [], []
    for i, declaration in enumerate(filter(None, map(str.strip, params.split(',')))):
        field = PARAM.fullmatch(declaration)
        if not field:
            raise ValueError(f'Unsupported argument for {name}: {declaration}')
        mutable, array, kind = field.groups()
        typ, layout = TYPES[kind]
        if array:
            declarations.append(f'{typ}[] a{i}')
            layouts.extend(('ADDRESS', 'JAVA_LONG'))
            args.extend((f'p{i}', f'(long) a{i}.length'))
            # A separate, aligned slice for each argument. Never expose a JVM heap
            # address to the DLL or retain an array after the synchronous call.
            offset = ' + '.join(sizes) or '0L'
            sizes.append(f'8L * a{i}.length')
            data.append(f'            var p{i} = frame.asSlice({offset}, 8L * a{i}.length);')
            data.append(f'            MemorySegment.copy(a{i}, 0, p{i}, {layout}, 0, a{i}.length);')
            if mutable:
                reads.append(f'            MemorySegment.copy(p{i}, {layout}, 0, a{i}, 0, a{i}.length);')
        elif not mutable:
            declarations.append(f'{typ} a{i}')
            layouts.append(layout)
            args.append(f'a{i}')
        else:
            raise ValueError(f'Only slices may be mutable in {name}')
    if sizes:
        data.insert(0, '            var frame = engine.arguments(' + ' + '.join(sizes) + ');')
    descriptor = ', '.join([native_type] + layouts)
    handle = f'        static final MethodHandle {name} = resolve("hb_{name}", FunctionDescriptor.of({descriptor}));'
    lines = [
        f'    public static {java_type} {name}({", ".join(declarations)}) {{',
        '        var engine = BloodGeometry.beginRule();',
        '        try {',
        *data,
        f'            {java_type} result = ({java_type}) Group{group}.{name}.invokeExact({", ".join(args)});',
        f'            engine.acceptRule({group});',
        *reads,
        '            return result;',
        '        } catch (Throwable error) {',
        f'            throw engine.ruleFailure("{name}", error);',
        '        } finally {',
        '            engine.endRule();',
        '        }',
        '    }',
    ]
    return handle, '\n'.join(lines)


def catalog(target):
    """Expose the native class policy once, before Spigot registers any abilities."""
    data = (ROOT / 'rules/catalog.blood').read_text('utf-8')
    flags = re.findall(r'(?m)^priv const catalog_flag_(\w+): i32 = (\d+)$', data)
    rows = re.findall(r'(?m)^priv const catalog_row_(\w+): u64 = (\d+)$', data)
    if not flags or not rows or [int(i) for _, i in rows] != list(range(len(rows))):
        raise ValueError('Catalog rows must map one-to-one to ability definitions')
    lines = [
        'package com.projectsevenhavens.util;',
        '',
        '// Generated from rules/catalog.blood. No native calls on the getter path.',
        'public final class BloodCatalog {',
        '    static void link() {}',
        *[f'    public static final BloodCatalog {name};' for name, _ in rows],
        *[f'    public final boolean {attr};' for attr, _ in flags],
        '    public final long getCooldown;',
        '    public final double getCollisionRadius;',
        '    private BloodCatalog(int flags, long cost, double radius) {',
        *[f'        {attr} = (flags & {bit}) != 0;' for attr, bit in flags],
        '        getCooldown = cost;',
        '        getCollisionRadius = radius;',
        '    }',
        '    static {',
        f'        var flags = new int[{len(rows)}];',
        '        var costs = new long[flags.length];',
        '        var radii = new double[flags.length];',
        '        if (!BloodRules.catalog_load(flags, costs, radii))',
        '            throw new IllegalStateException("Blood catalog size mismatch");',
        *[f'        {name} = new BloodCatalog(flags[{i}], costs[{i}], radii[{i}]);' for name, i in rows],
        '    }',
        '}',
    ]
    target.write_text('\n'.join(lines) + '\n', encoding='utf-8', newline='\n')


def tuning(target, source):
    """Marshal typed Blood settings in one startup request, including the
    original numeric widths Bukkit uses to choose the YAML representation."""
    entries = re.findall(r'(?m)^priv const tuning_(\w+): (i32|i64|bool|f64|f32) = ', source)
    if not entries or len(entries) != len(set(k for k, _ in entries)):
        raise ValueError('Missing or duplicated tuning defaults')
    decl, assignments, pages, dispatch = [], [], [], []
    for start in range(0, len(entries), 96):
        page = f'tuning_page_{start}'
        items = [f'priv fn {page}(mut ints: [i64], mut reals: [f64]) {{']
        for index, (key, kind) in enumerate(entries[start:start + 96], start):
            dest = 'reals' if kind in ('f64', 'f32') else 'ints'
            typ = TYPES[kind][0]
            expr = f'tuning_{key}'
            value = f'{dest}[{index}]'
            if kind == 'i32':
                expr += '.to_i64()'
                value = '(int) ' + value
            elif kind == 'f32':
                expr += '.to_f64()'
                value = '(float) ' + value
            elif kind == 'bool':
                expr = f'if {expr} {{ 1 }} else {{ 0 }}'
                value += ' != 0'
            if key.startswith('Quota_'):
                if kind != 'i32':
                    raise ValueError(f'Expected an integer budget for {key}')
                typ = 'BloodQuota'
                value = f'quotas.computeIfAbsent({value}, BloodQuota::new)'
            items.append(f'    {dest}[{index}] = {expr}')
            decl.append(f'    public static final {typ} {key};')
            assignments.append(f'        {key} = {value};')
        pages.extend(items + ['}', ''])
        dispatch.append(f'    {page}(mut ints, mut reals)')
    pages.extend([
        'pub fn tuning_load(mut ints: [i64], mut reals: [f64]) -> bool {',
        f'    if ints.len() != {len(entries)} || reals.len() != {len(entries)} {{ return false }}',
        *dispatch,
        '    true',
        '}',
    ])
    java = [
        'package com.projectsevenhavens.util;',
        '',
        '// Typed defaults supplied by the DLL before configuration loads.',
        'public final class BloodTuning {',
        '    private BloodTuning() {}',
        '    static void link() {}',
        *decl,
        '    static {',
        f'        var ints = new long[{len(entries)}];',
        '        var reals = new double[ints.length];',
        '        if (!BloodRules.tuning_load(ints, reals))',
        '            throw new IllegalStateException("Blood tuning table size mismatch");',
        '        var quotas = new java.util.HashMap<Integer, BloodQuota>();',
        *assignments,
        '    }',
        '}',
    ]
    target.write_text('\n'.join(java) + '\n', encoding='utf-8', newline='\n')
    print(f'Bound {len(entries)} native gameplay settings.', flush=True)
    return source + '\n' + '\n'.join(pages) + '\n'


def gates(target, source):
    """Connect ordered Blood decision rules to lazy Spigot observations."""
    for path in sorted((ROOT / 'decisions').glob('*.blood')):
        source += '\n// decisions/' + path.name + '\n' + path.read_text('utf-8')
    entries = re.findall(r'(?m)^priv fn gates_rule_(\w+)\(([^)]+)\) -> i32 \{', source)
    if not entries or len(entries) != len(set(k for k, _ in entries)):
        raise ValueError('Missing or duplicated cast guard')
    fields, init, functions, pages, lookup = [], [], [], [], []
    offset = 0
    for i, (name, args) in enumerate(entries):
        n = len(args.split(','))
        if not 1 <= n <= 30:
            raise ValueError('Unsupported guard size ' + name)
        params = ', '.join(f'v[{j+1}]' for j in range(n))
        fields.append(f'    public static final BloodGate {name};')
        init.append(f'        {name} = plans.next({n});')
        if i % 32 == 0:
            calls = []
            arms = []
            page = i // 32
        arms.append(f'        {i} => gates_rule_{name}({params}),')
        calls.append(f'    if !gates_materialize({i}, {n}, {offset}, mut rows, mut values, mut paths) {{ return false }}')
        offset += 2 * n
        if i % 32 == 31 or i == len(entries)-1:
            functions += [
                f'priv fn gates_group_{page}(id: i32, v: [i32]) -> i32 {{',
                '    match id {', *arms, '        _ => -2,', '    }', '}',
                f'priv fn gates_build_{page}(mut rows: [i32], mut values: [i32], mut paths: [i32]) -> bool {{',
                *calls, '    true', '}', '']
            lookup.append(f'    if id <= {i} {{ return gates_group_{page}(id, v) }}')
            pages.append(f'    if !gates_build_{page}(mut rows, mut values, mut paths) {{ return false }}')
    functions += [
        'priv fn gates_observe(id: i32, v: [i32]) -> i32 {', *lookup, '    -2', '}',
        'priv fn gates_build(mut rows: [i32], mut values: [i32], mut paths: [i32]) -> bool {',
        f'    if rows.len() != {offset} {{ return false }}', *pages, '    true', '}',
    ]
    java = [
        'package com.projectsevenhavens.util;',
        '',
        '// No world state is cached. Blood supplies two continuations per observation.',
        'public final class BloodGate {',
        '    static void link() {}',
        '    public final int probe;',
        '    private final BloodGate no, yes;',
        '    private BloodGate(int probe, BloodGate no, BloodGate yes) {',
        '        this.probe = probe;',
        '        this.no = no;',
        '        this.yes = yes;',
        '    }',
        '    public BloodGate observe(boolean answer) { return answer ? yes : no; }',
        '    public boolean accept() {',
        '        if (probe > 0) throw new IllegalStateException("Missing Spigot observation");',
        '        return probe == -1;',
        '    }',
        '    // The DLL emits a forward-only table. Build it backwards and reuse both terminals.',
        '    private static final class Plans {',
        '        private final int[] rows;',
        '        private int base;',
        '        private final BloodGate[] nodes = new BloodGate[32];',
        '        Plans(int[] rows) {',
        '            this.rows = rows;',
        '            nodes[0] = new BloodGate(-1, null, null);',
        '            nodes[1] = new BloodGate(0, null, null);',
        '        }',
        '        BloodGate next(int count) {',
        '            for (int i = count; i > 0; i--) {',
        '                int pos = base + (i - 1) * 2;',
        '                nodes[i + 1] = new BloodGate(i, nodes[1 + rows[pos]], nodes[1 + rows[pos+1]]);',
        '            }',
        '            base += count * 2;',
        '            return nodes[2];',
        '        }',
        '    }',
        *fields, '    static {',
        f'        var rows = new int[{offset}];',
        '        if (!BloodRules.gates_load(rows, new int[31], new int[31]))',
        '            throw new IllegalStateException("Invalid Blood decision table");',
        '        var plans = new Plans(rows);',
        *init, '    }', '}',
    ]
    target.write_text('\n'.join(java) + '\n', encoding='utf-8', newline='\n')
    print(f'Bound {len(entries)} decision trees with {offset//2} live probes.', flush=True)
    return source + '\n' + '\n'.join(functions) + '\n'


def generate(stage):
    native = stage / 'havens'
    native.mkdir(exist_ok=True)
    target = stage / 'src/main/java/com/projectsevenhavens/util/BloodRules.java'
    catalog(target.with_name('BloodCatalog.java'))
    # Later batches can subsume an earlier per-point routine. Expose only
    # functions called by the final adapters, retaining internal native calls.
    requested = set()
    # A native export is a boundary entry, not a regular Blood function.
    # Use a separate export thunk only for rules called by both languages.
    # This also keeps internal calls inside the caller's single trap scope.
    modules = sorted((ROOT / 'rules').glob('*.blood'))
    texts = {path: path.read_text('utf-8-sig') for path in modules}
    balance = ROOT / 'rules/tuning.blood'
    texts[balance] = tuning(target.with_name('BloodTuning.java'), texts[balance])
    decisions = ROOT / 'rules/gates.blood'
    texts[decisions] = gates(target.with_name('BloodGate.java'), texts[decisions])
    referenced = set(re.findall(r'\b(\w+)\s*\(', '\n'.join(SIGNATURE.sub('', body) for body in texts.values())))
    for path in target.parent.parent.rglob('*.java'):
        if path != target:
            requested.update(re.findall(r'\bBloodRules\s*(?:\.|::)\s*([a-z]\w*)', path.read_text('utf-8-sig')))
    source = [(ROOT / 'core/lib.blood').read_text('utf-8')]
    symbols, groups, inits, holders, methods = ['hb_batch'], [], [], [], []
    operations = []
    for path in modules:
        group = len(groups)
        text = texts[path]
        matches = list(SIGNATURE.finditer(text))
        if not matches or len(matches) != len(re.findall(r'(?m)^pub\s+fn\s+', text)):
            raise ValueError(f'Expected typed public functions in {path.name}')
        groups.append(path.stem)
        for opcode, value in OPCODE.findall(text):
            if not opcode.startswith(path.stem + '_op_') or not 1 <= int(value) <= 15:
                raise ValueError(f'Invalid operation {opcode} in {path.name}')
            operations.append(f'    public static final int {opcode.upper()} = {value};')
        inits.append(f'        Group{group}.link();')
        handles = []
        for m in matches:
            name, params, result = m.groups()
            if not name.startswith(path.stem + '_') or 'hb_' + name in symbols:
                raise ValueError(f'Unexpected or duplicate export {name} in {path.name}')
            if requested and name not in requested:
                continue
            handle, method = binding(name, params, result, group)
            handles.append(handle)
            methods.append(method)
            symbols.append('hb_' + name)
        holders.extend([f'    private static final class Group{group} {{', *handles, '        static void link() {}', '    }'])
        entries = []
        def annotate(m):
            name, params, result = m.groups()
            local = re.sub(r'^pub\s+fn', 'priv fn', m[0])
            if requested and name not in requested:
                return local
            export = f'@export("hb_{name}")\n'
            if name in referenced:
                values = ', '.join(p.split(':', 1)[0].strip() for p in params.split(',') if p.strip())
                entries.append(export + f'pub fn bridge_{name}({params}) -> {result} {{\n    {name}({values})\n}}')
                return local
            return export + m[0]
        source.extend([f'// rules/{path.name}', SIGNATURE.sub(annotate, text), *entries])
    if not methods:
        raise ValueError('Missing Blood gameplay rules')
    native_source = '\n\n'.join(source)
    (native / 'lib.blood').write_text(native_source, encoding='utf-8', newline='\n')
    package = (ROOT / 'core/package.blood').read_text('utf-8')
    manifest = package.replace('["hb_batch"]', '[' + ', '.join(f'"{s}"' for s in symbols) + ']')
    (native / 'package.blood').write_text(manifest, encoding='utf-8', newline='\n')
    java = [
        'package com.projectsevenhavens.util;',
        '',
        'import java.lang.foreign.*;',
        'import java.lang.invoke.MethodHandle;',
        'import static java.lang.foreign.ValueLayout.*;',
        '',
        '// Generated from the Blood signatures. Contains only marshalling and native calls.',
        'public final class BloodRules {',
        '    private BloodRules() {}',
        '    private static SymbolLookup library;',
        '    static final String[] GROUPS = {' + ', '.join('"' + v + '"' for v in groups) + '};',
        f'    static final int COUNT = {len(methods)};',
        '    static void link(SymbolLookup dll) {',
        '        library = dll;',
        *inits,
        '    }',
        '    private static MethodHandle resolve(String name, FunctionDescriptor descriptor) {',
        '        return Linker.nativeLinker().downcallHandle(library.findOrThrow(name), descriptor);',
        '    }',
        *operations, *holders, *methods, '}',
    ]
    target.write_text('\n'.join(java) + '\n', encoding='utf-8', newline='\n')
    print(f'Generated {len(methods)} typed calls from {len(groups)} gameplay modules.', flush=True)


if __name__ == '__main__':
    generate(Path(sys.argv[1]).resolve(strict=True))
