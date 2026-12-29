package com.github.lunatrius.schematica.client;
import static com.github.lunatrius.schematica.client.Hg.*;import static com.github.lunatrius.schematica.client.HgPlug.*;
import com.github.lunatrius.schematica.client.gui.*;import com.github.lunatrius.schematica.config.*;import com.github.lunatrius.schematica.station.*;
import net.minecraft.core.*;import net.minecraft.core.registries.*;import net.minecraft.world.item.*;import net.minecraft.world.level.material.*;import net.neoforged.neoforge.fluids.*;import net.neoforged.neoforge.fluids.capability.IFluidHandler.FluidAction;import java.util.*;
/** Liquids in the lists of materials, before and after the start, and how fast a pump keeps up. */
class HgPlugList{
 static final BlockPos P=HgPlug.P;
 static String name(Item i){return BuiltInRegistries.ITEM.getKey(i).getPath();}
 static Map<String,String> menu(){return c(()->{var x=ClientSchematic.get().getMaterials();var r=new TreeMap<String,String>();for(var i:x.getItems())r.put(name(i),x.getAvailable(i)+"/"+x.getPlaced(i)+"/"+x.getRequired(i));return r;});}
 static Map<String,String> rows(){return c(()->{var r=new TreeMap<String,String>();if(m.screen instanceof StationScreen q)for(var o:(List<?>)f(q,"rows")){r.put(name((Item)call(o,"item")),call(o,"have")+"/"+call(o,"needed"));}return r;});}
 static Object call(Object o,String n){try{var x=o.getClass().getDeclaredMethod(n);x.setAccessible(true);return x.invoke(o);}catch(Exception e){throw new RuntimeException(e);}}
 static void open()throws Exception{s(()->{St.open(sp(),st());return 0;});w(3000);}
 static void close()throws Exception{c(()->{m.player.closeContainer();return 0;});w(200);}
 static void press()throws Exception{c(()->{for(var b:m.screen.children())if(b instanceof net.minecraft.client.gui.components.AbstractButton q&&q.getMessage().getString().equals(net.minecraft.network.chat.Component.translatable("schematica.gui.startprint").getString()))q.onPress();return 0;});for(int i=0;i<100&&job()[0]==null;i++)w(30);}
 static void main()throws Exception{world();boolean iron=fl("createbigcannons:molten_cast_iron")!=null;
  var at=new ArrayList<String>(List.of("0 0 0 stone","1 0 0 stone","2 0 0 oak_fence[waterlogged=true]","4 0 0 water","5 0 0 water","6 0 0 water","10 0 6 lava","11 0 6 lava"));if(iron)at.addAll(List.of("0 0 10 createbigcannons:molten_cast_iron","1 0 10 createbigcannons:molten_cast_iron"));
  clear();station();plugAt(P,Direction.WEST);tank(T);w(300);fill(T,Direction.EAST,"minecraft:water",8000);chest(new ItemStack(Items.STONE,64),new ItemStack(Items.LAVA_BUCKET));src(at.toArray(String[]::new));
  var want=new TreeMap<>(Map.of("stone","0/0/2","oak_fence","0/0/1","water_bucket","0/0/4","lava_bucket","0/0/2"));if(iron)want.put("molten_cast_iron_bucket","0/0/2");ok("menu knows the liquids",want,menu());
  heat(100000);s(()->{try{var q=StationBlockEntity.class.getDeclaredField("owner");q.setAccessible(true);q.set(st(),sp().getUUID());}catch(Exception e){throw new RuntimeException(e);}return 0;}); open();var r=new TreeMap<>(Map.of("stone","64/2","oak_fence","0/1","water_bucket","8/4","lava_bucket","1/2"));if(iron)r.put("molten_cast_iron_bucket","0/2");ok("station before the start",r,rows());shot("list_before");
  press();w(3500);var g=rows();log("after the start {} {}",g,String.join(" ",job()));ok("station waits for the fence","NO_MATERIAL",job()[1]);ok("the same in the running print",Map.of("oak_fence","0/1","water_bucket","8/4","lava_bucket","1/2"),pick(g,"oak_fence","water_bucket","lava_bucket"));shot("list_after");close();
  c(()->{m.setScreen(new MaterialsScreen());return 0;});w(2500);var u=menu();ok("menu counts plug and chests","8/0/4",u.get("water_bucket"));ok("and the bucket","1/0/2",u.get("lava_bucket"));shot("list_menu");c(()->{m.setScreen(null);return 0;});
  // the rest: fence into the chest, lava runs out, then the plug text
  s(()->{((net.minecraft.world.level.block.entity.BaseContainerBlockEntity)lv().getBlockEntity(S.offset(1,1,0))).setItem(5,new ItemStack(Items.OAK_FENCE));return 0;});w(2500);log("now {}",String.join(" ",job()));open();shot("list_wait");close();
  c(()->{m.setScreen(new MaterialsScreen());return 0;});w(3000);u=menu();log("menu later {}",u);ok("placed water is counted","4/4",u.get("water_bucket").substring(2));c(()->{m.setScreen(null);return 0;});
  clear();station();heat(100000);w(300);
  // crossed out: the lava is left out
  src("0 0 0 stone","4 0 4 lava");c(()->{ClientSchematic.get().getMaterials().toggle(Materials.Mark.IGNORED,Items.LAVA_BUCKET);return 0;});chest(new ItemStack(Items.STONE,5),new ItemStack(Items.LAVA_BUCKET,1));start();finish(6000);ok("crossed out liquid is left out",Map.of("lava_bucket",1,"stone",4),left());c(()->{ClientSchematic.get().getMaterials().toggle(Materials.Mark.IGNORED,Items.LAVA_BUCKET);return 0;});
  end();}
 static void pumps()throws Exception{world();for(int rpm:new int[]{256,128})for(int size:new int[]{1000,16000})pump(rpm==256?"water":"lava",rpm,size);
  s(()->{ServerConfig.LIQUID_BUFFER.set(16000);return 0;});end();}
 static Map<String,String> pick(Map<String,String> a,String... k){var r=new HashMap<String,String>();for(var x:k)r.put(x,a.get(x));return r;}
 static void pump(String kind,int rpm,int size)throws Exception{s(()->{ServerConfig.LIQUID_BUFFER.set(size);return 0;});clear();station();plugAt(P,Direction.WEST);var X=S.offset(-5,0,0);
  set(S.offset(-2,0,0),"create:fluid_pipe[north=false,south=false,east=true,west=true,up=false,down=false]");set(S.offset(-3,0,0),"create:mechanical_pump[facing=east]");set(S.offset(-4,0,0),"create:fluid_pipe[north=false,south=false,east=true,west=true,up=false,down=false]");tank(X);tank(X.above());tank(X.above(2));tank(X.above(3));set(S.offset(-3,0,1),"create:cogwheel[axis=x]");set(S.offset(-4,0,1),"create:creative_motor[facing=east]{ScrollValue:"+rpm+"}");w(700);
  int put=0;for(int i=0;i<4;i++)put+=fill(X,Direction.DOWN,"minecraft:"+kind,32000);w(rpm==128?16000:9000);ok("buffer full "+rpm+" "+size,size,buf(P).getAmount());
  var a=new String[24];for(int i=0;i<24;i++)a[i]=(i%12)+" 0 "+i/12+" "+kind;chest();heat(100000);src(a);int[] put2={0};java.util.function.Consumer<net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent> count=e->put2[0]++;net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.NORMAL,false,net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent.class,count);start();long t=s(()->lv().getGameTime());finish(60000);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(count);long d=s(()->lv().getGameTime())-t;w(100);
  int end=buf(P).getAmount()+amount(X,Direction.DOWN);int src=s(()->{int n=0;for(int i=0;i<24;i++)if(lv().getFluidState(AT.offset(i%12,0,i/12)).isSource())n++;return n;});log("PUMP {} rpm, buffer {}: 24 blocks in {} ticks, used {}, placed by the station {}",rpm,size,d,put-end,put2[0]);ok("all there",24,src);ok("nothing lost "+rpm+" "+size,put2[0]*1000,put-end);}
}
