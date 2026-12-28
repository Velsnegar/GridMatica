package com.github.lunatrius.schematica.station;
import static com.github.lunatrius.schematica.station.QaBench.*;
import com.github.lunatrius.schematica.config.*;import com.github.lunatrius.schematica.schematic.*;
import net.minecraft.core.*;import net.minecraft.core.registries.*;import net.minecraft.resources.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.state.properties.*;import net.minecraft.world.level.material.*;
import net.neoforged.neoforge.capabilities.*;import net.neoforged.neoforge.fluids.*;import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;
import java.util.*;
/** 50 stations at 64 blocks per second with and without liquid plugs, and 500 plugs that only wait. The tanks are those of Create. */
public class QaLiquid{
  static final int N=50;static BlockPos tank(int i){return at(i).offset(-2,0,0);}
  static void plug(BlockPos p,Direction d){lv().setBlock(p,StationContent.PLUG.get().defaultBlockState().setValue(PlugBlock.FACING,d).setValue(PlugBlock.WINDOW,true),3);}
  static int fill(BlockPos t,Fluid f){lv().setBlock(t,BuiltInRegistries.BLOCK.get(ResourceLocation.parse("create:fluid_tank")).defaultBlockState(),3);var h=lv().getCapability(Capabilities.FluidHandler.BLOCK,t,Direction.EAST);return h==null?0:h.fill(new FluidStack(f,8000),FluidAction.EXECUTE);}
  static void round(String n,Schematic c,boolean plugs,Fluid f,int heat,ItemStack coal)throws Exception{
    s(()->{for(int i=0;i<N;i++){var b=station(at(i),Blocks.SPONGE,5);St.heat(b,heat);St.set(b,0,coal.copy());if(plugs){plug(at(i).west(),Direction.WEST);if(fill(tank(i),f)!=8000)throw new RuntimeException("no tank");}}return 0;});Thread.sleep(1500);
    for(int i=0;i<N;i++){final int k=i;var j=job(c,at(k).offset(0,1,2));s(()->{St.at(lv(),at(k)).start(j);return 0;});}
    int[] a={0};s(()->{for(int i=0;i<N;i++)a[0]-=St.job(St.at(lv(),at(i)))[3];return 0;});long t=System.nanoTime();measure(n,120);s(()->{for(int i=0;i<N;i++){var q=St.job(St.at(lv(),at(i)));a[0]+=q==null?0:q[3];}return 0;});
    log(n+" rate per station "+String.format(Locale.ROOT,"%.1f",a[0]/((System.nanoTime()-t)/1e9)/N)+"/s, first is "+s(()->St.status(St.at(lv(),at(0))))+(plugs?", tank "+s(()->lv().getCapability(Capabilities.FluidHandler.BLOCK,tank(0),Direction.EAST).getFluidInTank(0).getAmount()):""));
    s(()->{for(int i=0;i<N;i++){var b=St.at(lv(),at(i));if(St.job(b)!=null)b.act(StationMenu.Action.CANCEL);lv().setBlock(at(i).west(),Blocks.AIR.defaultBlockState(),3);lv().setBlock(tank(i),Blocks.AIR.defaultBlockState(),3);St.set(b,0,ItemStack.EMPTY);for(var p:BlockPos.betweenClosed(at(i).offset(0,1,2),at(i).offset(15,40,17)))lv().setBlock(p,Blocks.AIR.defaultBlockState(),18);}return 0;});Thread.sleep(500);}
  static void run()throws Exception{force(B.offset(112,0,56),9,true);Thread.sleep(6000);measure("nothing",60);var c=cube(16,40,16,Blocks.COBBLESTONE);var coal=new ItemStack(Items.COAL_BLOCK,64);
    for(int i=0;i<2;i++){round("coal",c,false,null,0,coal);round("lava",c,true,Fluids.LAVA,0,coal);}
    var w=new Schematic(16,40,16);for(var p:BlockPos.betweenClosed(0,0,0,15,39,15))w.setBlockState(p,p.getX()%2==0&&p.getZ()%2==0&&p.getY()%2==0?Blocks.GLASS_PANE.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED,(p.getX()+p.getZ()*8+p.getY()*64)%128==0):Blocks.COBBLESTONE.defaultBlockState());
    round("water from buckets",w,false,null,2_000_000_000,ItemStack.EMPTY);round("water from plugs",w,true,Fluids.WATER,2_000_000_000,ItemStack.EMPTY);
    s(()->{for(int i=0;i<500;i++){var p=B.offset(i%25*4,0,i/25*4);lv().setBlock(p,StationContent.STATION.get().defaultBlockState(),3);}return 0;});Thread.sleep(500);measure("500 stations",100);
    s(()->{for(int i=0;i<500;i++){var p=B.offset(i%25*4,0,i/25*4);plug(p.west(),Direction.WEST);fill(p.offset(-2,0,0),i%2==0?Fluids.LAVA:Fluids.WATER);}return 0;});Thread.sleep(1500);measure("500 stations with a plug each",200);}
}
