load "$NCARG_ROOT/lib/ncarg/nclscripts/csm/gsn_csm.ncl"
load "$NCARG_ROOT/lib/ncarg/nclscripts/csm/gsn_code.ncl"
load "$NCARG_ROOT/lib/ncarg/nclscripts/wrf/WRFUserARW.ncl"
load "$NCARG_ROOT/lib/ncarg/nclscripts/csm/contributed.ncl"
;load "$NCARG_ROOT/lib/ncarg/nclscripts/shapefile_utils.ncl"
load "shapefile_utils.ncl"
load "myres.ncl"
begin

;==============================================
  nx = 481
  ny = 481
  olon = new(nx,float)
  olat = new(ny,float)

  do rr = 0,ny-1
   olat(rr) = 22.5+0.0025*rr
  end do
  do cc = 0,nx-1
   olon(cc) = 112.3+0.0025*cc
  end do

  olon!0          = "lon"
  olon@long_name  = "lon"
  olon@units      = "degrees-east"
  olon&lon        = olon
  olat!0          = "lat"
  olat@long_name  = "lat"
  olat@units      = "degrees_north"
  olat&lat        = olat

;========================================
 datadir = getenv("DATADIR")
  picdir = getenv("PICDIR")
  ymdh = getenv("YMDH")
  ii = toint(getenv("II"))

  wfilename = systemfunc("ls "+datadir+"/wea"+ymdh+"0000.csv")

  cfile = ii+1

  mdata =  asciiread(wfilename,-1,"string")
  mcode = str_get_field(mdata(1::), 1,",")
  mlat = stringtofloat(str_get_field(mdata(1::), 4,","))
  mlon = stringtofloat(str_get_field(mdata(1::), 3,","))
  ws =  stringtofloat(str_get_field(mdata(1::), 5,","))
  wd = stringtofloat(str_get_field(mdata(1::), 6,","))

  ws@_FillValue = -999.
  wd@_FillValue = -999.

 uv = wind_component(ws,wd,0)
  u = uv(0,:)
  v = uv(1,:)


  opt = True
  shp_filename1="/home/model/AQM/sdata/shp/GD/FS.shp"

  
  if(.not.all(ismissing(ws))) then
  mscan = (/0.3,0.2,0.1/)
  interp_u = obj_anal_ic_deprecated(mlon,mlat,u,olon,olat,mscan, False)
  interp_v = obj_anal_ic_deprecated(mlon,mlat,v,olon,olat,mscan, False)

  u_mask = shapefile_mask_data(interp_u,shp_filename1,opt)
  v_mask = shapefile_mask_data(interp_v,shp_filename1,opt)

  u_mask@_FillValue = -999.
  v_mask@_FillValue = -999.
  end if  

  plen = dimsizes(mlat)
 ;=====================================================================

;  pm25@_FillValue = -999.
  rscan = (/1.0,0.5,0.2/)

       system("mkdir -p "+picdir+"/uv")
       if ( cfile .lt. 10 ) then
       wks = gsn_open_wks("png",picdir+"/uv/srf-0"+cfile)
       else
       wks = gsn_open_wks("png",picdir+"/uv/srf-"+cfile)
       end if 

        
       ctime = ymdh
       map_res@gsnRightString       = ctime 
       map = gsn_csm_map(wks,map_res)
 
       if(.not.all(ismissing(ws))) then
       vector = gsn_csm_vector(wks,u_mask,v_mask,vec_res)
       overlay(map,vector)
       end if
       
      pres = True
      pres@gsLineColor = "navyblue"
      pres@gsLineThicknessF = 2.
      poly = gsn_add_shapefile_polylines(wks, map,"/home/model/AQM/sdata/shp/FS_ZJ_WGS84/FS_ZJ_WGS84.shp",pres)
    

     draw(map)
   

     frame(wks) 
     delete(wks)
     delete(map)
;-------------------------------------------------------------------


end
