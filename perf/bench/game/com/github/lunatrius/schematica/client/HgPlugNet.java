package com.github.lunatrius.schematica.client;
import static com.github.lunatrius.schematica.client.HgNet.*;
import com.github.lunatrius.schematica.config.*;import com.github.lunatrius.schematica.station.*;
import net.minecraft.core.*;import net.minecraft.world.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.*;import net.minecraft.world.phys.*;import java.util.*;
/** A plug on a dedicated server: what the two players see, the wrench, and a print that burns its lava and places it. */
class HgPlugNet{
 static final BlockPos S=new BlockPos(100,-60,130),P=S.west();
 static String at(BlockPos p){return p.getX()+" "+p.getY()+" "+p.getZ();}
 static String see()throws Exception{return Hg.c(()->Hg.m.level.getBlockEntity(P) instanceof PlugBlockEntity b?b.getView().liquid().getAmount()+" "+b.getView().ticks()+" "+b.getView().material()+" "+Hg.m.level.getBlockState(P).getValue(PlugBlock.WINDOW):"none");}
 static void one()throws Exception{x("fill 90 -60 125 115 -56 140 air","tp @a "+(S.getX()+.5)+" -60 "+(S.getZ()+3.5)+" 180 30","clear @a","gamemode survival @a","setblock "+at(S)+" schematica:print_station","setblock "+at(S.east())+" schematica:print_cable","setblock "+at(S.offset(1,1,0))+" barrel","item replace block "+at(S.offset(1,1,0))+" container.0 with stone 40","setblock "+at(P)+" schematica:liquid_plug[facing=west]{buffer:{id:\"minecraft:lava\",amount:1000}}","give P1 schematica:wrench");Hg.w(1500);
  ok("P1 sees the lava","1000 20000 true false",see());use(P);Hg.w(900);ok("the wrench opens it","1000 20000 true true",see());HgNet.stage(8);Hg.w(2500);
  x("fill "+at(new BlockPos(106,-60,132))+" "+at(new BlockPos(110,-60,136))+" air","clear P1");var f=ClientConfig.getSchematicDirectory().resolve("plugnet.nbt");Hg.c(()->{ClientSchematic.unload();ClientSchematic.load(f);return 0;});for(int i=0;i<100&&Hg.c(()->ClientSchematic.get())==null;i++)Hg.w(50);Hg.c(()->{ClientSchematic.get().setOrigin(new BlockPos(106,-60,132));return 0;});
  use(S);Hg.w(900);ok("menu","StationScreen",Hg.c(()->Hg.m.screen==null?"none":Hg.m.screen.getClass().getSimpleName()));Hg.shot("net_menu");
  Hg.c(()->{for(var b:Hg.m.screen.children())if(b instanceof net.minecraft.client.gui.components.AbstractButton q&&q.getMessage().getString().equals(net.minecraft.network.chat.Component.translatable("schematica.gui.startprint").getString()))q.onPress();return 0;});Hg.w(1500);Hg.shot("net_print");Hg.w(9000);Hg.c(()->{Hg.m.player.closeContainer();return 0;});
  ok("stones came",10,Hg.c(()->{int n=0;for(int i=0;i<10;i++)if(Hg.m.level.getBlockState(new BlockPos(106+i,-60,132)).is(Blocks.STONE))n++;return n;}));ok("10 blocks burnt 100 mB","900 20000 true true",see());Hg.log("PLUGNET P1 {} good, {} bad",HgNet.good,HgNet.bad);}
 static void two()throws Exception{await(8);Hg.w(300);ok("P2 sees the same","1000 20000 true true",see());Hg.log("PLUGNET P2 {} good, {} bad",HgNet.good,HgNet.bad);Hg.w(3000);}
}
