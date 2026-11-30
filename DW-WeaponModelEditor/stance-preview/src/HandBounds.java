package stance;

import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.entity.player.EntityPlayer;
import com.tom.cpm.shared.MinecraftClientAccess;
import com.tom.cpm.shared.config.Player;
import com.tom.cpm.shared.definition.ModelDefinition;
import com.tom.cpm.shared.definition.ModelDefinitionLoader;
import com.tom.cpm.shared.model.Cube;
import com.tom.cpm.shared.model.PartRoot;
import com.tom.cpm.shared.model.PlayerModelParts;
import com.tom.cpm.shared.model.RenderedCube;
import com.tom.cpm.shared.model.RootModelElement;

// Read the outside face of a custom arm in model pixels. This only shifts the held item.
final class HandBounds {
    private static final Map<ModelDefinition,Float> cache=new WeakHashMap<ModelDefinition,Float>();
    static float outerFaceShift(EntityLivingBase owner) {
        if(!(owner instanceof EntityPlayer)||MinecraftClientAccess.get()==null)return 0;
        ModelDefinitionLoader loader=MinecraftClientAccess.get().getDefinitionLoader();
        if(loader==null)return 0;
        Player<?> player=loader.getLoadedPlayer(((EntityPlayer)owner).func_146103_bH());
        ModelDefinition def=player==null?null:player.getModelDefinition();
        if(def==null)return 0;
        Float known=cache.get(def);
        if(known!=null)return known;
        PartRoot part=def.getModelElementFor(PlayerModelParts.RIGHT_ARM);
        RootModelElement root=part==null?null:part.getMainRoot();
        if(root==null||root.children==null)return 0;
        float offset=0;
        for(RenderedCube child:root.children){
            Cube b=child.getCube();
            if(b==null||!child.doDisplay()||b.size==null||b.size.y<5||b.pos==null||b.rotation==null)continue;
            if(Math.abs(b.pos.x)+Math.abs(b.pos.y)+Math.abs(b.pos.z)>.001f)continue;
            if(Math.abs(b.rotation.x)+Math.abs(b.rotation.y)+Math.abs(b.rotation.z)>.001f)continue;
            offset=b.offset.x+3f;break;
        }
        cache.put(def,offset);
        return offset;
    }
}