package com.wbpluto.glimstats;
import java.util.Arrays;
public final class MetricRowsTest {
 private static int checks;
 private static void expect(int[] widths,int gap,int available,int... ends){
  int[] actual=MetricRows.plan(widths,gap,available);checks++;
  if(!Arrays.equals(actual,ends))throw new AssertionError(Arrays.toString(actual)+" != "+Arrays.toString(ends));
 }
 public static void main(String[] args){
  expect(new int[0],10,100);
  expect(new int[]{20,20,20,20,20},5,120,5); // exact fit stays in one row
  expect(new int[]{20,20,20,20,20},5,119,3,5);
  expect(new int[]{20,20,20,20,20},5,69,2,4,5);
  expect(new int[]{20,20,20,20,20},5,44,1,2,3,4,5);
  expect(new int[]{80,20,20,20,20},5,110,2,5); // 3+2 fails, balanced 2+3 fits
  expect(new int[]{20,20,20,20},5,45,2,4);
  expect(new int[]{20,20,20},5,45,2,3);
  expect(new int[]{100},5,100,1);
  expect(new int[]{80,80,80,10,10},5,100,1,2,4,5); // 4 rows needed for balance
  System.out.println("MetricRows: "+checks+" checks passed");
 }
}
