import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;
import org.objectweb.asm.*;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.Remapper;

public final class IsolateAssets {
    private static final int API = Opcodes.ASM5;
    private static final String PREFIX = "techguns/";
    private static final String ITEMS = PREFIX + "client/renderer/item/";
    private static final Remapper RENAME = new Remapper() {
        @Override public String map(String name) {
            return name.startsWith(PREFIX) ? "dw/tgassets/" + name.substring(PREFIX.length()) : name;
        }
    };

    private static byte[] isolate(byte[] bytes, boolean original) {
        ClassReader reader = new ClassReader(bytes);
        String owner = reader.getClassName();
        ClassWriter out = new ClassWriter(0);
        ClassVisitor names = new ClassRemapper(out, RENAME);
        reader.accept(new ClassVisitor(API,names) {
            @Override public MethodVisitor visitMethod(int access,String name,String desc,String sig,String[] exceptions) {
                MethodVisitor target = super.visitMethod(access,name,desc,sig,exceptions);
                if (original && owner.startsWith(ITEMS) && (access & Opcodes.ACC_ABSTRACT) == 0
                        && (name.equals("renderScope") || name.equals("drawMuzzleFX") || name.equals("drawExtraEffects")
                        || name.equals("renderItem") || name.equals("translateScopeRecoil") || name.equals("isZooming"))) {
                    target.visitCode();
                    if (desc.endsWith("Z")) {
                        target.visitInsn(Opcodes.ICONST_0);
                        target.visitInsn(Opcodes.IRETURN);
                    } else {
                        if (!desc.endsWith("V")) throw new IllegalStateException(owner + " " + name + desc);
                        target.visitInsn(Opcodes.RETURN);
                    }
                    int args = (access & Opcodes.ACC_STATIC) == 0 ? 1 : 0;
                    for (Type type : Type.getArgumentTypes(desc)) args += type.getSize();
                    target.visitMaxs(desc.endsWith("Z") ? 1 : 0,args);
                    target.visitEnd();
                    return null;
                }
                if (owner.equals(ITEMS + "RenderFragGrenade")) {
                    return new MethodVisitor(API,target) {
                        @Override public void visitFieldInsn(int opcode,String fieldOwner,String field,String type) {
                            if (opcode == Opcodes.GETSTATIC && fieldOwner.equals(PREFIX + "debug/Keybinds")
                                    && type.equals("D")) super.visitInsn(Opcodes.DCONST_0);
                            else super.visitFieldInsn(opcode,fieldOwner,field,type);
                        }
                    };
                }
                if (owner.equals(PREFIX + "client/models/ModelModel")) {
                    return new MethodVisitor(API,target) {
                        @Override public void visitLdcInsn(Object value) {
                            super.visitLdcInsn("techguns".equals(value) ? "dwstancesample" : value);
                        }
                    };
                }
                return target;
            }
        },0);
        return out.toByteArray();
    }

    private static void write(ZipOutputStream out,byte[] bytes,boolean original,Set<String> seen) throws IOException {
        String name=RENAME.map(new ClassReader(bytes).getClassName()) + ".class";
        if (!seen.add(name)) return;
        out.putNextEntry(new ZipEntry(name));
        out.write(isolate(bytes,original));
        out.closeEntry();
    }

    public static void main(String[] args) throws IOException {
        Set<String> seen = new HashSet<>();
        try (ZipFile addon = new ZipFile(args[0]); ZipFile tech = new ZipFile(args[1]);
             ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(Paths.get(args[3])))) {
            Enumeration<? extends ZipEntry> entries = addon.entries();
            while (entries.hasMoreElements()) {
                ZipEntry e = entries.nextElement();
                if (e.getName().endsWith(".class")) write(out, read(addon,e),false,seen);
            }
            for (String name : Files.readAllLines(Paths.get(args[2]))) {
                if (name.trim().isEmpty()) continue;
                ZipEntry e = tech.getEntry(name);
                if (e == null) throw new FileNotFoundException(name);
                write(out,read(tech,e),true,seen);
            }
        }
    }

    private static byte[] read(ZipFile zip,ZipEntry entry) throws IOException {
        try (InputStream data=zip.getInputStream(entry)) { return data.readAllBytes(); }
    }
}
