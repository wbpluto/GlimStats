package com.wbpluto.glimstats;
public final class MetricsTest {
 private static void expect(boolean value){if(!value)throw new AssertionError();}
 public static void main(String[] args){
  expect(Metrics.gpu("pct 6%")==6);
  expect(Metrics.gpu("pair 250 1000")==25);
  expect(Metrics.gpu("pair 0 0")==-1);
  expect(Metrics.gpu("pair 1001 1000")==-1);
  expect(Metrics.gpu("pct 101")==-1);
  expect(Metrics.gpu("unsupported")==-1);
  expect(Metrics.gpu("GPU frequency 600000")==-1);
  expect(Metrics.rate(1000,2024,1000)==1024);
  expect(Metrics.rate(1000,2024,2000)==512);
  expect(Metrics.rate(2000,1000,1000)==-1);
  expect(Metrics.rate(-1,1000,1000)==-1);
  expect(Metrics.rate(1000,1000,1000)==0);
  expect(Metrics.rate(1000,2000,0)==-1);
  expect(Metrics.speed(1024).equals("1.0 KiB/s"));
  expect(Metrics.speed(1048576).equals("1.0 MiB/s"));
  expect(Metrics.percent(25,100)==25);
  expect(Metrics.percent(-1,100)==-1);
  long[] counters=Metrics.cpuCounters("cpu  100 20 30 400 50 6 7 8 90 10");
  expect(counters[0]==621&&counters[1]==450);
  expect(Metrics.cpuCounters("cpu0 1 2 3 4 5 6 7 8")==null);
  expect(Metrics.cpuCounters("cpu 1 2")==null);
  expect(Metrics.cpuCounters("cpu 1 2 3 -4 5 6 7 8")==null);
  expect(Metrics.cpuCounters("cpu 9223372036854775807 2 3 4 5 6 7 8")==null);
  System.out.println("22 metric parsing/counter checks passed");
 }
}
