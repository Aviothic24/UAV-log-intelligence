"""Prepare the app's drone asset from the owner's own background-removed photograph.
Geometry is never altered: only (1) crop to the drone, (2) replace edge colours contaminated by the old
background with the colour of the nearest solid drone pixel, (3) mild contrast/sharpness on RGB. Alpha is kept as supplied.
Usage: python tools/process_drone.py <cutout.png> <out.png>"""
import sys, numpy as np
from PIL import Image, ImageEnhance, ImageFilter
from scipy import ndimage as ndi
src,dst=sys.argv[1:3]
im=Image.open(src).convert("RGBA"); arr=np.array(im); a=arr[:,:,3]
a[a<10]=0; arr[:,:,3]=a                                              # drop near-invisible speckle only
ys,xs=np.where(a>0); pad=10
box=(max(xs.min()-pad,0),max(ys.min()-pad,0),min(xs.max()+pad,arr.shape[1]),min(ys.max()+pad,arr.shape[0])); arr=arr[box[1]:box[3],box[0]:box[2]]; a=arr[:,:,3]
solid=a>=235                                                        # trustworthy colour pixels
idx=ndi.distance_transform_edt(~solid,return_distances=False,return_indices=True)
rgb=arr[:,:,:3].copy(); edge=(a>0)&~solid
rgb[edge]=arr[:,:,:3][idx[0][edge],idx[1][edge]]                     # defringe
img=Image.fromarray(rgb,"RGB")
img=ImageEnhance.Contrast(img).enhance(1.10); img=ImageEnhance.Brightness(img).enhance(1.04)
img=img.filter(ImageFilter.UnsharpMask(radius=1.4,percent=70,threshold=3))
out=Image.merge("RGBA",(*img.split(),Image.fromarray(a)))
if out.width>1100: out=out.resize((1100,round(out.height*1100/out.width)),Image.LANCZOS)
out.save(dst,optimize=True); print("saved",dst,out.size)
