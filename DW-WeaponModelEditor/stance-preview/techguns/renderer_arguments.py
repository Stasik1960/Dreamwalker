"""Read the original held model registration constants from the Java distribution."""
import re
import subprocess


CALL = re.compile(r'// Method techguns/client/renderer/item/(\w+)\."<init>":\(Ltechguns/client/models/ModelMultipart;Lnet/minecraft/util/ResourceLocation;([FZI]+)\)V')
REGISTER = re.compile(r'// Method net/minecraftforge/client/MinecraftForgeClient\.registerItemRenderer:')
ITEM = re.compile(r'// Field techguns/TGuns\.(\w+):')
RESOURCE = '// Method net/minecraft/util/ResourceLocation."<init>"'


def constant(line):
    op, _, comment = line.strip().partition('//')
    op = op.split()[1:]
    if op[0] in ('bipush','sipush'):
        return op[1]
    if op[0].startswith(('iconst_','fconst_')):
        return op[0][-1] if not op[0].endswith('m1') else '-1'
    if op[0] in ('ldc','ldc_w'):
        return comment.strip().split()[1].rstrip('f')
    raise ValueError('Unknown source constructor opcode: ' + line)


def original_arguments(jar, javap):
    disassembly = subprocess.check_output([javap,'-classpath',jar,'-p','-c','techguns.client.ClientProxy'],
                                          encoding='utf-8')
    item = signature = renderer = None
    code = []
    results = {}
    recording = False
    for line in disassembly.splitlines():
        if found := ITEM.search(line):
            item = found[1]
            signature = renderer = None
            recording = False
        if RESOURCE in line:
            recording = True
            code = []
        elif found := CALL.search(line):
            renderer, signature = found.groups()
            recording = False
        elif REGISTER.search(line):
            if item and signature:
                args = [constant(op) for op in code]
                if len(args) != len(signature):
                    raise ValueError(f'{item} has {len(args)} arguments for {signature}: {args}')
                results[item] = (renderer, signature, args)
            item = signature = renderer = None
            recording = False
        elif recording:
            code.append(line)
    return results
