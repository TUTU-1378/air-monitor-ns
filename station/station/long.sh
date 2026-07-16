#!/bin/bash
source ~/.bashrc
symd=20260623
eymd=20260629
ymd=${symd}
while [ $ymd -le $eymd ];do
for((ii=0;ii<24;ii++));do
ymdh=`date -d "$ymd + $ii hour" +%Y%m%d%H`
echo $ymdh
cd /home/model/AQM/macros/draw/station
./plot_stn.sh  ${ymdh}
done
ymd=`date -d "$ymd + 1 day" +%Y%m%d`
done
