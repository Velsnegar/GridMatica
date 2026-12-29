package com.github.lunatrius.schematica.client;
import static com.github.lunatrius.schematica.client.Hg.*;import static com.github.lunatrius.schematica.client.HgPlug.*;import static com.github.lunatrius.schematica.client.HgQa.*;
import com.github.lunatrius.schematica.config.*;import com.github.lunatrius.schematica.station.*;import com.github.lunatrius.schematica.wand.*;
import net.minecraft.core.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.entity.*;import net.minecraft.world.phys.*;import net.neoforged.neoforge.network.PacketDistributor;
import java.nio.file.*;import java.util.*;
/** A client that does not keep to the rules, and a game that ends without saving. */
class HgHack{
 static byte[] bytes()throws Exception{return c(()->PrintData.encode(ClientSchematic.get().getSchematic(),(p,b)->true));}
 static int menu()throws Exception{return s(()->sp().containerMenu.containerId);}
 static void begin(int id,BlockPos at,String name,int n){c(()->{PacketDistributor.sendToServer(new StationNetwork.UploadStart(id,at,name,n));return 0;});}
 static void part(byte[] b){c(()->{PacketDistributor.sendToServer(new StationNetwork.UploadPart(b));return 0;});}
 static void send(int id,BlockPos at,byte[] b){begin(id,at,"hack",b.length);for(int i=0;i<b.length;i+=30000)part(Arrays.copyOfRange(b,i,Math.min(b.length,i+30000)));}
 static int running()throws Exception{var f=up().getDeclaredField("RUNNING");f.setAccessible(true);return ((Map<?,?>)f.get(null)).size();}
 static long files0;
 /** Nothing came of it: no print, no file, nothing that waits, and the player is still there. */
 static void nothing(String n)throws Exception{for(int i=0;i<60&&s(()->preparing().size())>0;i++)w(50);w(350);ok(n+": connected",true,c(()->m.player!=null&&m.getConnection()!=null&&m.getConnection().getConnection().isConnected()));ok(n+": no print",null,job()[0]);ok(n+": nobody waits",0,s(()->preparing().size()));ok(n+": no file",files0,files());}
 static int open()throws Exception{s(()->{St.open(sp(),st());return 0;});w(300);return menu();}
 static void hack()throws Exception{world();speed(200);station();slot(new ItemStack(Items.COAL,5));chest(new ItemStack(Items.STONE,64));src(stones(20));files0=files();var good0=bytes();var R=new Random(5);
  var junk=new byte[9000];R.nextBytes(junk);
  part(good0);nothing("part without a start");
  int id=open();c(()->{m.player.closeContainer();return 0;});w(300);send(id,AT,good0);nothing("closed menu");
  id=open();send(id+1,AT,good0);nothing("wrong menu");
  for(int n:new int[]{0,-1,Integer.MIN_VALUE,Integer.MAX_VALUE}){begin(id,AT,"x",n);part(good0);nothing("size "+n);}
  begin(id,AT,"x",good0.length-1);part(good0);nothing("more than told");begin(id,AT,"x",good0.length+1);part(good0);w(200);ok("still waits for the rest",1,s(()->running()));begin(id,AT,"x",-5);nothing("replaced by a bad start");ok("forgotten",0,s(()->running()));
  send(id,AT,junk);nothing("junk");for(int i=0;i<60;i++){var x=good0.clone();for(int k=0;k<=i%4;k++)x[R.nextInt(x.length)]=(byte)R.nextInt();begin(id,new BlockPos(29000000,0,0),"x",x.length);part(x);w(30);}nothing("60 damaged");
  send(id,new BlockPos(29999999,Integer.MAX_VALUE,-29999999),good0);nothing("far away");send(id,AT.atY(Integer.MAX_VALUE-1),good0);for(int i=0;i<100&&job()[0]!=null;i++)w(50);log("above the world: {}",(Object)job());s(()->{if(St.job(st())!=null){sp().containerMenu.clickMenuButton(sp(),2);}return 0;});w(300);nothing("cancelled");
  for(int i=0;i<3000;i++){int k=i;begin(id,new BlockPos(29000000,0,0),"n"+k,100000);if(i%3==0)part(new byte[10]);}nothing("3000 starts");begin(id,AT,"x",-1);
  var many=new byte[2000000];send(id,AT,many);nothing("two million zeros");
  cmd("gamemode adventure @a");w(200);id=open();send(id,AT,good0);nothing("adventure");s(()->{for(int i=-3;i<50;i++)sp().containerMenu.clickMenuButton(sp(),i);return 0;});cmd("gamemode spectator @a");w(200);send(id,AT,good0);nothing("spectator");cmd("gamemode survival @a");w(200);
  // each action a hundred times while it prints
  speed(20);chest(new ItemStack(Items.STONE,64));id=open();send(id,AT,good0);w(400);ok("the honest one prints",true,job()[0]!=null);send(id,AT.above(3),good0);w(300);s(()->{var r=new Random(1);for(int i=0;i<400;i++){int a=r.nextInt(10);if(a!=2)sp().containerMenu.clickMenuButton(sp(),a);}return 0;});w(300);s(()->{sp().containerMenu.clickMenuButton(sp(),1);sp().containerMenu.clickMenuButton(sp(),6);return 0;});speed(200);w(200);finish(9000);log("after the buttons {} mode {}",left(),s(()->St.mode(st())));int there=s(()->{int n=0;for(var p:BlockPos.betweenClosed(AT,AT.offset(9,9,9)))if(lv().getBlockState(p).is(Blocks.STONE))n++;return n;});ok("stones there and in the chest",64,there+left().getOrDefault("stone",0));
  // dies, leaves for the nether, closes the menu in the middle of sending
  clear();station();slot(new ItemStack(Items.COAL,5));chest(new ItemStack(Items.STONE,64));id=open();begin(id,AT,"x",good0.length);part(Arrays.copyOf(good0,20));w(200);cmd("effect clear @a","kill @a");w(1500);c(()->{m.player.respawn();m.setScreen(null);return 0;});w(1500);part(Arrays.copyOfRange(good0,20,good0.length));w(300);log("sent on after death: {} running {}",(Object)job(),s(()->running()));s(()->{if(St.job(st())!=null)StOps.cancel(st());return 0;});w(300);nothing("death");ok("not kept for the dead",0,s(()->running()));
  cmd("effect give @a resistance infinite 255 true");cam(S.getX()+.5,S.getY(),S.getZ()+3.5,180,35);w(2500);id=open();begin(id,AT,"x",good0.length);part(Arrays.copyOf(good0,20));w(200);cmd("execute in the_nether run tp @a 0 100 0");w(4000);part(Arrays.copyOfRange(good0,20,good0.length));w(1500);log("sent on from the nether: {}",s(()->lv().getBlockEntity(S)==null?"not loaded":Arrays.toString(St.job(st()))));cmd("execute in overworld run tp @a "+S.getX()+" "+S.getY()+" "+(S.getZ()+3));w(3000);finish(9000);
  // packets of the wand without a wand, and with silly numbers
  cmd("clear @a");c(()->{for(int i=0;i<200;i++){PacketDistributor.sendToServer(new WandNetwork.TakeBack());PacketDistributor.sendToServer(new WandNetwork.Resize(i*1000));PacketDistributor.sendToServer(new WandNetwork.Choose(Blocks.BEDROCK));}return 0;});w(300);cmd("give @a schematica:emerald_wand");w(300);c(()->{m.player.getInventory().selected=0;m.player.connection.send(new net.minecraft.network.protocol.game.ServerboundSetCarriedItemPacket(0));for(int i:new int[]{Integer.MIN_VALUE,-1,0,1<<30,Integer.MAX_VALUE}){PacketDistributor.sendToServer(new WandNetwork.Resize(i));}PacketDistributor.sendToServer(new WandNetwork.Choose(Blocks.WATER));PacketDistributor.sendToServer(new WandNetwork.Choose(Blocks.AIR));PacketDistributor.sendToServer(new WandNetwork.Choose(Blocks.OAK_DOOR));return 0;});w(400);
  log("wand after it {}",s(()->sp().getMainHandItem().getComponentsPatch().toString()));ok("alive",true,s(()->sp().isAlive()));end();}
 // ------- the game ends without saving
 static final int N=400;static BlockPos at(int i){return new BlockPos(98000,-60,98060+i*30);}
 static void base1(int i)throws Exception{var p=at(i);cmd("fill 97965 -60 "+(p.getZ()-4)+" 98040 -50 "+(p.getZ()+16)+" air","fill 97965 -61 "+(p.getZ()-4)+" 98040 -61 "+(p.getZ()+16)+" smooth_stone");cam(p.getX()+.5,p.getY(),p.getZ()+2.5,180,35);w(1500);
  s(()->{lv().setBlock(p,StationContent.STATION.get().defaultBlockState(),3);lv().setBlock(p.east(),Block.updateFromNeighbourShapes(StationContent.CABLE.get().defaultBlockState(),lv(),p.east()),3);lv().setBlock(p.offset(1,1,0),Blocks.BARREL.defaultBlockState(),3);var be=(BaseContainerBlockEntity)lv().getBlockEntity(p.offset(1,1,0));for(int k=0;k<8;k++)be.setItem(k,new ItemStack(Items.STONE,64));St.set(St.at(lv(),p),0,new ItemStack(Items.COAL,32));return 0;});w(300);}
 static void go(int i,byte[] b)throws Exception{var p=at(i);cam(p.getX()+.5,p.getY(),p.getZ()+2.5,180,35);w(700);s(()->{St.open(sp(),St.at(lv(),p));return 0;});w(300);int id=menu();send(id,p.offset(6,0,5),b);for(int k=0;k<60&&s(()->St.job(St.at(lv(),p)))==null;k++)w(50);c(()->{m.player.closeContainer();return 0;});log("print {} {}",i,s(()->Arrays.toString(St.job(St.at(lv(),p)))));}
 static int[] tally(int i){var p=at(i);return s(()->{int n=0,c=0;for(var q:BlockPos.betweenClosed(p.offset(6,0,5),p.offset(16,9,10)))if(lv().getBlockState(q).is(Blocks.STONE))n++;if(lv().getBlockEntity(p.offset(1,1,0)) instanceof BaseContainerBlockEntity be)for(int k=0;k<27;k++)c+=be.getItem(k).getCount();return new int[]{n,c};});}
 static void kill1()throws Exception{HgPlug.world();src(stones(N));var b=bytes();cmd("gamemode creative @a");for(int i=0;i<4;i++)base1(i);speed(20);for(int i=0;i<4;i++)go(i,b);w(4000);
  cmd("save-all flush");w(1500);for(int i=0;i<4;i++)log("at the save {}",Arrays.toString(tally(i)));
  Files.writeString(dir().resolveSibling("qa_ids.txt"),String.join("\n",List.of(ids(1),ids(2))));
  // number 3 ends after the last save: start, save at once, fast to the end
  w(3000);s(()->{for(int i=0;i<3;i++)St.paused(St.at(lv(),at(i)),true);return 0;});speed(400);for(int k=0;k<200&&s(()->St.job(St.at(lv(),at(3))))!=null;k++)w(50);log("number 3 done {}",Arrays.toString(tally(3)));
  var d=dir();var l=new ArrayList<Path>();try(var x=Files.list(d)){x.forEach(l::add);}log("files {}",l.size());for(int i=0;i<3;i++)log("killed at {} {}",i,Arrays.toString(tally(i)));
  log("HALT");w(500);Runtime.getRuntime().halt(0);}
 static long left0;static Path dir(){return m.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).resolve("data/neomatica_prints");}
 static String ids(int i){return s(()->StOps.id(St.at(lv(),at(i))));}
 static void kill2()throws Exception{SAID.clear();net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientChatReceivedEvent.System e)->SAID.add(e.getMessage().getString()));cmd("tick unfreeze","gamemode creative @a");speed(200);
  for(int i=0;i<4;i++){int j=i;cam(at(i).getX()+.5,at(i).getY(),at(i).getZ()+2.5,180,35);w(2500);log("again {} {} {} {}",i,s(()->Arrays.toString(St.job(St.at(lv(),at(j))))),s(()->St.status(St.at(lv(),at(j)))),Arrays.toString(tally(i)));for(int k=0;k<200&&s(()->St.job(St.at(lv(),at(j))))!=null;k++)w(50);
   var t=tally(i);log("end {} {} said {}",i,Arrays.toString(t),SAID);ok("nothing made or lost "+i,512,t[0]+t[1]);if(i==0)ok("all there",N,t[0]);if(i==3)ok("number 3 ends its work",N,t[0]);}
  log("files {}",files());var d=dir();HgMulti.leave();w(1500);try(var x=Files.list(d)){left0=x.count();}ok("no files after a clean stop",0L,left0);end();}
}
