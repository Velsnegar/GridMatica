package com.github.lunatrius.schematica.client;
import static com.github.lunatrius.schematica.client.Hg.*;import static com.github.lunatrius.schematica.client.HgPlug.*;import static com.github.lunatrius.schematica.client.HgQa.*;
import com.github.lunatrius.schematica.station.*;
import net.minecraft.core.*;import net.minecraft.core.registries.*;import net.minecraft.world.entity.item.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.*;import net.minecraft.world.level.block.state.*;import net.minecraft.world.level.block.state.properties.*;import net.minecraft.world.phys.*;
import net.neoforged.neoforge.capabilities.Capabilities;import net.neoforged.neoforge.items.*;
import java.util.*;
/** Every block of every mod that holds items, touched by two cables: nothing may be built that was not paid, nothing may be lost. */
class HgStore{
 static final String FILTER=System.getenv("STORES");static final int W=9,H=9;static BlockPos at(int i){return new BlockPos(98200+(i%W)*12,-60,98000+(i/W)*7);}
 static IItemHandler of(BlockPos p,Direction d){return lv().getCapability(Capabilities.ItemHandler.BLOCK,p,d);}
 static int put(BlockPos p,ItemStack x){for(var d:new Direction[]{Direction.DOWN,Direction.EAST,null}){var h=of(p,d);if(h==null)continue;for(int i=0;i<h.getSlots()&&!x.isEmpty();i++)x=h.insertItem(i,x,false);if(x.isEmpty())break;}return x.getCount();}
 static Map<String,Integer> has(BlockPos p){var best=new TreeMap<String,Integer>();for(var d:new Direction[]{Direction.DOWN,Direction.EAST,null}){var h=of(p,d);if(h==null)continue;var r=new TreeMap<String,Integer>();for(int i=0;i<h.getSlots();i++){var x=h.getStackInSlot(i);if(!x.isEmpty())r.merge(id(x.getItem()).replace("minecraft:",""),x.getCount(),Integer::sum);}r.forEach((k,v)->best.merge(k,v,Math::max));}return best;}
 static int gives(BlockPos p,Item i){int n=0;for(var d:Direction.values()){var h=of(p,d);int g=0;for(int k=0;h!=null&&k<h.getSlots();k++)if(h.getStackInSlot(k).is(i))g+=h.extractItem(k,64,true).getCount();n=Math.max(n,g);}return n;}
 static void run()throws Exception{world();cmd("gamemode creative @a","tick unfreeze");cam(98254,-45,98030,0,60);w(4000);
  src(stones(20));var stones=HgHack.bytes();src("0 0 0 oak_slab[waterlogged=true]","1 0 0 oak_slab[waterlogged=true]","2 0 0 oak_slab[waterlogged=true]");var wet=HgHack.bytes();
  var list=new ArrayList<BlockState>();int[] n=new int[3];var pos=new BlockPos(98240,-40,98030);
  for(var b:BuiltInRegistries.BLOCK){var k=BuiltInRegistries.BLOCK.getKey(b);if(!(b instanceof EntityBlock)||k.getNamespace().equals("schematica")||b instanceof ShulkerBoxBlock&&b!=Blocks.SHULKER_BOX)continue;
   try{s(()->{lv().setBlock(pos,b.defaultBlockState(),2|16);boolean any=false;for(var d:Direction.values())any|=of(pos,d)!=null;any|=of(pos,null)!=null;if(any&&(FILTER==null||k.toString().matches(FILTER)))list.add(b.defaultBlockState());lv().setBlock(pos,Blocks.AIR.defaultBlockState(),2|16);return 0;});}catch(Throwable e){n[2]++;s(()->{lv().removeBlockEntity(pos);lv().setBlock(pos,Blocks.AIR.defaultBlockState(),2|16);return 0;});}}
  log("{} blocks hold items, {} cannot stand alone",list.size(),n[2]);
  for(int round=0;round<2;round++){boolean water=round==1;var b=water?wet:stones;int used=0;for(int from=0;from<list.size();from+=W*H){var part=list.subList(from,Math.min(list.size(),from+W*H));int cnt=part.size();
    cmd("fill 98195 -60 97995 98312 -57 98035 air","fill 98195 -60 98036 98312 -57 98070 air","fill 98195 -61 97995 98312 -61 98070 smooth_stone");killItems0();w(200);var before=new ArrayList<Map<String,Integer>>();
    s(()->{for(int i=0;i<cnt;i++){var p=at(i);var c=StationContent.CABLE.get().defaultBlockState();var x=p.offset(1,1,0);try{lv().setBlock(p,StationContent.STATION.get().defaultBlockState(),3);lv().setBlock(x,part.get(i),3);if(water){put(x,new ItemStack(Items.OAK_SLAB,3));for(int k=0;k<3;k++)put(x,new ItemStack(Items.WATER_BUCKET));}else put(x,new ItemStack(Items.STONE,10));for(var q:new BlockPos[]{p.east(),p.east(2),p.offset(2,1,0)})lv().setBlock(q,Block.updateFromNeighbourShapes(c,lv(),q),3);St.set(St.at(lv(),p),0,new ItemStack(Items.COAL,5));}catch(Throwable e){log("cannot place {} {}",part.get(i),e.toString());}before.add(null);}return 0;});w(500);
    s(()->{for(int i=0;i<cnt;i++){before.set(i,has(at(i).offset(1,1,0)));var st=lv().getBlockEntity(at(i)) instanceof StationBlockEntity q?q:null;if(st!=null)StOps.start(st,sp(),b,at(i).offset(0,0,2));}return 0;});w(4200);
    int[] u=new int[1];s(()->{for(int i=0;i<cnt;i++){var p=at(i);var x=p.offset(1,1,0);var name=BuiltInRegistries.BLOCK.getKey(part.get(i).getBlock());int built=0;for(var q:BlockPos.betweenClosed(p.offset(0,0,2),p.offset(9,2,6))){var z=lv().getBlockState(q);if(z.is(water?Blocks.OAK_SLAB:Blocks.STONE)&&(!water||z.getValue(BlockStateProperties.WATERLOGGED))&&q.getX()<p.getX()+(water?3:10))built++;}
      var after=has(x);var was=before.get(i);String it=water?"oak_slab":"stone";int had=was.getOrDefault(it,0),left=after.getOrDefault(it,0);if(had==0)continue;u[0]++;int ground=0;for(var e:lv().getEntitiesOfClass(ItemEntity.class,new AABB(p).inflate(4,4,3)))if(e.getItem().is(Items.BUCKET))ground+=e.getItem().getCount();
      boolean fine=had-left==built&&built<=had;if(built==0&&(!water||was.getOrDefault("water_bucket",0)>0)&&gives(x,water?Items.OAK_SLAB:Items.STONE)>0&&(!water||gives(x,Items.WATER_BUCKET)>0)&&!name.getPath().contains("furnace")&&!name.getPath().contains("smoker")&&!name.getPath().contains("saw")&&!name.getPath().contains("crafter"))fine=false;if(water){int w0=was.getOrDefault("water_bucket",0),w1=after.getOrDefault("water_bucket",0);fine&=w0-w1==built;fine&=after.getOrDefault("bucket",0)+ground>=built;}
      if(!fine){bad++;log("BAD {} water {}: had {} built {} left {} buckets on the ground {} {}",name,water,was,built,after,ground,lv().getBlockEntity(p) instanceof StationBlockEntity q?St.status(q)+" "+St.missing(q):"");}else{good++;if(built==0)log("nothing taken from {}: {} {}",name,was,lv().getBlockEntity(p) instanceof StationBlockEntity q?St.status(q)+" "+St.missing(q):"");}
      if(lv().getBlockEntity(p) instanceof StationBlockEntity q)StOps.cancel(q);}return 0;});used+=u[0];}
   log("round {}: {} took the items",water?"water":"stone",used);}
  end();}
 static void killItems0(){cmd("kill @e[type=item]");}
}
