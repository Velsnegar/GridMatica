package com.github.lunatrius.schematica.station;
import com.github.lunatrius.schematica.schematic.*;import net.minecraft.core.*;import net.minecraft.server.level.*;import net.minecraft.world.item.*;import net.minecraft.world.level.block.state.*;import java.util.*;
public class St{
  public static StationBlockEntity at(ServerLevel l,BlockPos p){return (StationBlockEntity)l.getBlockEntity(p);}
  static Object f(Object o,String n){try{var f=StationBlockEntity.class.getDeclaredField(n);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new RuntimeException(e);}}
  public static String status(StationBlockEntity s){return f(s,"status").toString();}
  public static int heat(StationBlockEntity s){return (int)f(s,"heat");}
  public static int[] job(StationBlockEntity s){var j=(PrintJob)f(s,"job");return j==null?null:new int[]{j.cursor,j.order==null?-1:j.order.length,j.skipped,j.placed};}
  public static int chunks(StationBlockEntity s){return ((Set<?>)f(s,"chunks")).size();}
  public static ItemStack item(StationBlockEntity s,int i){return s.getItems().getStackInSlot(i);}
  public static void set(StationBlockEntity s,int i,ItemStack t){s.getItems().setStackInSlot(i,t);}
  public static void open(ServerPlayer p,StationBlockEntity s){p.openMenu(s,s.getBlockPos());}
  public static BlockState built(BlockState b){return StationRules.withoutExtras(PrintRules.target(b));}
  public static boolean done(BlockState want,BlockState is){return built(want)==is||StationRules.isDone(built(want),is)&&!StationRules.isBentRail(built(want),is);}
  public static Map<Item,Integer> cost(Schematic s){var m=new HashMap<Item,Integer>();for(var p:BlockPos.betweenClosed(BlockPos.ZERO,new BlockPos(s.getSize()).offset(-1,-1,-1))){var b=s.getBlockState(p);if(!b.isAir())StationRules.cost(built(b),net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),null).forEach((i,n)->m.merge(i,n,Integer::sum));}return m;}
  public static void heat(StationBlockEntity s,int n){try{var f=StationBlockEntity.class.getDeclaredField("heat");f.setAccessible(true);f.set(s,n);}catch(Exception e){throw new RuntimeException(e);}}
  public static String mode(StationBlockEntity s){return f(s,"mode")+" "+f(s,"protect");}
  public static Map<Item,Integer> need(StationBlockEntity s){try{var j=(PrintJob)f(s,"job");var c=new MaterialCount(j);for(int i=0;i<4000;i++){c.proceed((ServerLevel)s.getLevel());if(!c.get().isEmpty())return c.get();}return c.get();}catch(Exception e){throw new RuntimeException(e);}}
  public static void paused(StationBlockEntity s,boolean p){((PrintJob)f(s,"job")).paused=p;}
  public static Object missing(StationBlockEntity s){return f(s,"missing")+" at "+f(s,"concerned");}
  /** Places the block as a print does, with that data. Returns what it costs. */
  public static Map<Item,Integer> put(ServerLevel l,BlockPos p,BlockState b,net.minecraft.nbt.CompoundTag t){var s=BlockSettings.mayHave(b)?BlockSettings.of(l,p,b,t):null;l.setBlock(p,b,3);if(s!=null&&s.tag()!=null&&l.getBlockEntity(p)!=null)ModdedBlocks.instance.load(l.getBlockEntity(p),s.tag().copy());return StationRules.cost(b,net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),s);}
}
