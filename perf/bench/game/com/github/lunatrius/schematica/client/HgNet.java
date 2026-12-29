package com.github.lunatrius.schematica.client;
import com.github.lunatrius.schematica.wand.*;
import net.minecraft.core.*;import net.minecraft.world.*;import net.minecraft.world.entity.item.ItemEntity;import net.minecraft.world.item.*;import net.minecraft.world.level.block.*;import net.minecraft.world.phys.*;import net.neoforged.neoforge.network.PacketDistributor;import java.util.*;
/** Two players on a dedicated server. P1 is the operator and sets the stages with a block of wool that both can see. */
class HgNet extends Hg{
 static int good,bad;static void ok(String n,Object want,Object is){if(Objects.equals(want,is))good++;else{bad++;log("BAD {}: want {} is {}",n,want,is);}}
 static final BlockPos A=new BlockPos(100,-58,100),B=new BlockPos(108,-58,100),C=new BlockPos(3,-58,-3),K=new BlockPos(104,-60,106);
 static final List<Block> STAGE=List.of(Blocks.AIR,Blocks.WHITE_WOOL,Blocks.ORANGE_WOOL,Blocks.MAGENTA_WOOL,Blocks.LIGHT_BLUE_WOOL,Blocks.YELLOW_WOOL,Blocks.LIME_WOOL,Blocks.PINK_WOOL,Blocks.GRAY_WOOL);
 static void x(String... all)throws Exception{for(var q:all){c(()->{m.player.connection.sendCommand(q);return 0;});w(60);}w(350);}
 static void stage(int n)throws Exception{x("setblock "+K.getX()+" "+K.getY()+" "+K.getZ()+" "+net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(STAGE.get(n)).getPath());}
 static void await(int n)throws Exception{for(int i=0;i<600;i++){if(STAGE.indexOf(c(()->m.level.getBlockState(K).getBlock()))>=n)return;w(100);}log("BAD stage {} never came",n);}
 static void use(BlockPos p)throws Exception{c(()->m.gameMode.useItemOn(m.player,InteractionHand.MAIN_HAND,new BlockHitResult(Vec3.atCenterOf(p),Direction.SOUTH,p,false)));}
 static void prep(Block x,int n)throws Exception{c(()->{PacketDistributor.sendToServer(new WandNetwork.Choose(x));PacketDistributor.sendToServer(new WandNetwork.Resize(n));return 0;});w(400);}
 static void undo()throws Exception{c(()->{PacketDistributor.sendToServer(new WandNetwork.TakeBack());return 0;});w(400);}
 static int count(BlockPos o,Block b){return c(()->{int n=0;for(int i=-2;i<3;i++)for(int j=-2;j<3;j++)if(m.level.getBlockState(o.offset(i,j,0)).is(b))n++;return n;});}
 static String wall(BlockPos o){return "fill "+(o.getX()-2)+" "+(o.getY()-2)+" "+o.getZ()+" "+(o.getX()+2)+" "+(o.getY()+2)+" "+o.getZ()+" stone";}
 static int has(Item i){return c(()->{int n=0;var v=m.player.getInventory();for(int k=0;k<v.getContainerSize();k++)if(v.getItem(k).is(i))n+=v.getItem(k).getCount();return n;});}
 static void tally(String who)throws Exception{w(1200);String g=c(()->{var t=new TreeMap<String,Integer>();for(var e:m.level.entitiesForRendering())if(e instanceof ItemEntity i)t.merge(i.getItem().getItem().toString(),i.getItem().getCount(),Integer::sum);return t.toString();});log("TALLY {} own stone {} glass {} gold {} | wall stone {} glass {} gold {} | ground {}",who,has(Items.STONE),has(Items.GLASS),has(Items.GOLD_BLOCK),count(A,Blocks.STONE),count(A,Blocks.GLASS),count(A,Blocks.GOLD_BLOCK),g);}
 static void one()throws Exception{for(int i=0;i<900&&c(()->m.getConnection().getOnlinePlayers().size())<2;i++)w(100);w(1500);
  x("gamerule sendCommandFeedback false","tp @a 104.5 -58 104.5 180 0","gamerule doMobSpawning false");w(2500);x("fill 90 -60 90 120 -50 112 air","fill -8 -60 -8 8 -54 8 air",wall(A),wall(B),wall(C),"clear @a","gamemode survival @a","give @a schematica:emerald_wand","give P1 glass 64","give P2 gold_block 64");w(500);stage(1);
  prep(Blocks.GLASS,5);w(600);stage(2);both(Blocks.GLASS);w(1500);tally("P1");w(1500);
  // everybody takes back only what is theirs
  x("kill @e[type=item]","clear @a stone","gamemode creative @a",wall(A),wall(B));stage(3);prep(Blocks.GLASS,5);use(A);w(500);ok("P1 A",25,count(A,Blocks.GLASS));stage(4);w(2500);ok("P1 sees B of P2",25,count(B,Blocks.GOLD_BLOCK));stage(5);w(2000);ok("P2 undid its own",25,count(B,Blocks.STONE));ok("not that of P1",25,count(A,Blocks.GLASS));undo();ok("P1 undid",25,count(A,Blocks.STONE));
  // spawn protection
  x("tp @a 3.5 -58 1.5 180 0","gamemode survival @a","clear @a glass","clear @a gold_block","give P1 glass 64","give P2 gold_block 64");w(1500);stage(6);w(3500);ok("P2 changed nothing at spawn",25,count(C,Blocks.STONE));use(C);w(500);ok("the operator may",25,count(C,Blocks.GLASS));stage(7);w(2500);log("NET P1 {} good, {} bad",good,bad);w(1500);HgPlugNet.one();w(2500);x("stop");}
 static void both(Block mine)throws Exception{var r=new Random(mine.hashCode());for(int i=0;i<40;i++){var at=A.offset(r.nextInt(5)-2,r.nextInt(5)-2,0);if(r.nextInt(3)==0)c(()->{PacketDistributor.sendToServer(new WandNetwork.TakeBack());return 0;});else use(at);w(50);}}
 static void two()throws Exception{await(1);prep(Blocks.GOLD_BLOCK,5);await(2);both(Blocks.GOLD_BLOCK);w(1500);tally("P2");await(3);w(300);prep(Blocks.GOLD_BLOCK,5);await(4);ok("P2 sees A of P1",25,count(A,Blocks.GLASS));use(B);w(500);ok("P2 B",25,count(B,Blocks.GOLD_BLOCK));await(5);undo();ok("P2 back",25,count(B,Blocks.STONE));
  w(500);for(int i=0;i<100&&c(()->m.player.getX())>50;i++)w(100);w(2600);int g=has(Items.GOLD_BLOCK);use(C);w(700);ok("protected",25,count(C,Blocks.STONE));ok("has gold",64,g);ok("kept its items",g,has(Items.GOLD_BLOCK));log("P2 is operator: {}",c(()->m.player.hasPermissions(2)));w(3000);ok("sees that of P1",25,count(C,Blocks.GLASS));log("NET P2 {} good, {} bad",good,bad);HgPlugNet.two();}
}
