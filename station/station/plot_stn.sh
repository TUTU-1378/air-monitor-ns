#!/bin/bash
source ~/.bashrc
ymdh=${1:-$(date -d "-0 hour" +%Y%m%d%H)}
cd /home/model/AQM/macros/draw/station
./drawobs.sh $ymdh &
./drawpol.sh $ymdh &
./drawint.sh $ymdh &
./drawuv.sh $ymdh &
wait


