package com.github.lunatrius.schematica.client;
import static com.github.lunatrius.schematica.client.Hg.*;
import com.github.lunatrius.schematica.station.*;
import net.minecraft.client.*;import net.minecraft.core.*;import net.minecraft.world.item.*;import net.minecraft.util.*;import java.util.*;
/** The 3D station: numbers of the baked model, then photos. */
class HgStation{static int good,bad;static void ok(String n,boolean b,Object x){if(b)good++;else bad++;log((b?"ok  ":"BAD ")+n+" "+x);}
 static final int X=94010,Y=-60,Z=95330;
 static void put(int x,int y,int z,String b){cmd("setblock "+(X+x)+" "+(Y+y)+" "+(Z+z)+" "+b);}
 static String st(String f,String k,String l){return"schematica:print_station[facing="+f+",skin="+k+",light="+l+"]";}
 static void main()throws Exception{base();c(()->{m.options.hideGui=true;m.options.fov().set(40);
   for(var state:StationContent.STATION.get().getStateDefinition().getPossibleStates()){var b=m.getBlockRenderer().getBlockModel(state);int n=0,miss=0,out=0;float lo=99,hi=-99;var data=net.neoforged.neoforge.client.model.data.ModelData.EMPTY;
    for(int s=0;s<7;s++)for(var q:b.getQuads(state,s==6?null:Direction.values()[s],RandomSource.create(1),data,null)){n++;var sp=q.getSprite();if(sp.contents().name().toString().contains("missing"))miss++;int[] v=q.getVertices();for(int i=0;i<4;i++){for(int a=0;a<3;a++){float p=Float.intBitsToFloat(v[i*8+a])*16;lo=Math.min(lo,p);hi=Math.max(hi,p);}float u=(Float.intBitsToFloat(v[i*8+4])-sp.getU0())/(sp.getU1()-sp.getU0()),w=(Float.intBitsToFloat(v[i*8+5])-sp.getV0())/(sp.getV1()-sp.getV0());if(u<-.001||u>1.001||w<-.001||w>1.001)out++;}}
    ok("model "+state.getValue(StationBlock.FACING)+" "+state.getValue(StationBlock.SKIN)+" "+state.getValue(StationBlock.LIGHT),n>150&&miss==0&&out==0&&lo>-.01&&hi<16.01,n+" quads "+lo+".."+hi+" missing "+miss+" uv "+out);
    ok("solid as before",state.isCollisionShapeFullBlock(m.level,BlockPos.ZERO)&&state.isRedstoneConductor(m.level,BlockPos.ZERO)&&state.isFaceSturdy(m.level,BlockPos.ZERO,Direction.UP),"");}return 0;});
  cam(X+.5,Y,Z+4.5,180,5);w(3500);cmd("tick freeze","gamemode spectator @a","time set noon","weather clear","fill "+(X-12)+" -60 "+(Z-8)+" "+(X+12)+" -54 "+(Z+8)+" air");
  String[] li={"off","green","yellow","red"},fa={"south","east","north","west"},sk={"industrial","futuristic"};
  for(int k=0;k<2;k++)for(int i=0;i<4;i++)put(i*2-3,k*2,0,st("south",sk[k],li[i]));cam(X+.5,Y+.3,Z+8,180,4);w(1800);shot("lights_a");w(500);shot("lights_b");
  cam(X-3+1.9,Y+.1,Z+2.6,140,28);w(700);shot("near_ind");cam(X-3+1.9,Y+2.1,Z+2.6,140,28);w(700);shot("near_fut");
  cam(X-1+.5,Y-.9,Z+2.6,180,0);w(700);shot("front_ind");cam(X-1+.5,Y+1.1,Z+2.6,180,0);w(700);shot("front_fut");
  for(int k=0;k<2;k++)for(int i=0;i<4;i++)put(i*2-3,k*2,0,st(fa[i],sk[k],"green"));cam(X+4,Y+3,Z+6.5,150,25);w(1300);shot("facings");
  cmd("fill "+(X-4)+" -60 "+Z+" "+(X+4)+" -56 "+Z+" air");
  for(int k=0;k<2;k++){int x=k*5-4;put(x,0,-1,"stone_bricks");put(x-1,0,0,"stone_bricks");put(x,0,0,st("south",sk[k],"yellow"));put(x+1,0,0,"schematica:print_cable");put(x+2,0,0,"chest[facing=south]");put(x,1,0,"schematica:liquid_plug");}
  cam(X+3,Y+2,Z+6.5,155,22);w(1500);shot("neighbours");cam(X-2,Y+1.5,Z+4,150,25);w(700);shot("neighbours2");
  cmd("time set midnight");w(1500);shot("night");cmd("time set noon");
  s(()->{var p=m.getSingleplayerServer().getPlayerList().getPlayers().getFirst();p.getInventory().clearContent();p.getInventory().setItem(0,StationContent.STATION.toStack());return 0;});c(()->{m.options.hideGui=false;m.options.fov().set(70);m.options.guiScale().set(4);m.resizeDisplay();m.player.getInventory().selected=0;m.setScreen(new StationItems());return 0;});w(1300);shot("inventory");c(()->{m.setScreen(null);return 0;});cmd("gamemode creative @a");cam(X+.5,Y,Z+6.5,0,5);w(2500);shot("hand");
  if(System.getenv("FAST")==null)weight();cmd("tick unfreeze");log("STATION3D {} good, {} bad",good,bad);}
 /** Only the server stands still, so that the stations keep their light while the pictures go on. */
 static void lights()throws Exception{base();c(()->{m.options.hideGui=true;m.options.fov().set(40);return 0;});cam(X+.5,Y,Z+4.5,180,5);w(3500);cmd("gamemode spectator @a","time set noon","tick freeze","fill "+(X-12)+" -60 "+(Z-8)+" "+(X+12)+" -54 "+(Z+8)+" air");w(500);c(()->{m.level.tickRateManager().setFrozen(false);return 0;});
  String[] li={"off","green","yellow","red"},sk={"industrial","futuristic"};for(int k=0;k<2;k++)for(int i=0;i<4;i++)put(i*2-3,k*2-(k==0?0:1),0,st("south",sk[k],li[i]));cam(X+.5,Y-.4,Z+7,180,2);w(1500);var seen=new TreeMap<String,Integer>();for(int i=0;i<6;i++){shot("blink"+i);w(270);}
  cmd("time set midnight");cam(X+2.5,Y-.3,Z+3.2,180,5);w(2500);for(int i=0;i<4;i++){shot("dark"+i);w(270);}cmd("time set noon");
  cmd("fill "+(X-4)+" -60 "+Z+" "+(X+4)+" -56 "+Z+" air");put(0,0,0,st("south","industrial","green"));put(1,0,0,"schematica:rotation_hitch[facing=west]");put(-1,0,0,"schematica:print_cable");put(0,1,0,"schematica:liquid_plug");cam(X+2,Y+1.4,Z+4,155,22);w(1800);shot("hitch");cmd("tick unfreeze");log("STLIGHT done");}
 static void weight()throws Exception{cam(X+.5,Y+7,Z+14,180,28);c(()->{m.options.hideGui=true;return 0;});for(var id:new String[]{"air","furnace[facing=south,lit=true]",st("south","industrial","yellow"),st("south","futuristic","yellow")}){cmd("fill "+(X-10)+" -60 "+(Z-10)+" "+(X+9)+" -60 "+(Z+9)+" air");w(300);for(int i=0;i<20;i+=2)cmd("fill "+(X-10)+" -60 "+(Z-10+i)+" "+(X+9)+" -60 "+(Z-10+i)+" "+id);w(2500);long[] n={0};var o=new Object(){@net.neoforged.bus.api.SubscribeEvent public void on(net.neoforged.neoforge.client.event.RenderFrameEvent.Post e){n[0]++;}};net.neoforged.neoforge.common.NeoForge.EVENT_BUS.register(o);c(()->{m.options.framerateLimit().set(260);m.getWindow().setFramerateLimit(100000);return 0;});long t=System.nanoTime(),a=n[0];w(3500);double fps=(n[0]-a)*1e9/(System.nanoTime()-t);net.neoforged.neoforge.common.NeoForge.EVENT_BUS.unregister(o);log("200 blocks: {} {} fps",id,Math.round(fps));if(id.contains("industrial"))shot("many");}cmd("fill "+(X-10)+" -60 "+(Z-10)+" "+(X+9)+" -60 "+(Z+9)+" air");}
}
class StationItems extends net.minecraft.client.gui.screens.Screen{StationItems(){super(net.minecraft.network.chat.Component.empty());}
 @Override public void render(net.minecraft.client.gui.GuiGraphics g,int x,int y,float t){g.fill(0,0,width,height,0xFF8B8B8B);var a=List.of(StationContent.STATION.toStack(),StationContent.CABLE.toStack(),new ItemStack(Items.FURNACE));for(int i=0;i<3;i++){g.renderItem(a.get(i),20+i*20,8);g.pose().pushPose();g.pose().translate(10+i*110,40,0);g.pose().scale(6,6,1);g.renderItem(a.get(i),0,0);g.pose().popPose();}}}
