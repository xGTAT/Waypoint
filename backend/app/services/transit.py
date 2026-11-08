"""Drop-in city datasets; scheduled estimates, no live delays or walking-route claims."""
from pathlib import Path
import heapq
import json
import math
from zoneinfo import ZoneInfo
from app.services.dispatch import RouteOption

class TransitUnavailable(Exception): pass

def distance_m(a,b):
    la,lb=map(math.radians,[float(a[0]),float(b[0])])
    dl=math.radians(float(b[1])-float(a[1])); da=lb-la
    return 6371000 * 2 * math.asin(min(1,math.sqrt(math.sin(da/2)**2+math.cos(la)*math.cos(lb)*math.sin(dl/2)**2)))

def metro_routes(origin,dest,depart):
    datasets=[json.loads(p.read_text()) for p in (Path(__file__).parent.parent/'data').glob('*_metro.json')]
    city=next((d for d in datasets if any(distance_m(origin,(s['lat'],s['lng']))<30000 for s in d['stations'].values())),None)
    if city is None:raise TransitUnavailable('No transit data here yet.')
    stations=city['stations']
    point=lambda k:(stations[k]['lat'],stations[k]['lng'])
    near=lambda p:[(distance_m(p,point(k))*1.4,k) for k in stations if distance_m(p,point(k))*1.4<=1500]
    starts,ends=near(origin),near(dest)
    if not starts or not ends:raise TransitUnavailable('No metro station near both ends. Choose another mode.')
    local=depart.astimezone(ZoneInfo(city['timezone'])); service=city['service']
    peak=any(a<=local.hour<b for a,b in service['peak_windows'])
    wait=service['peak_headway_min'] if peak else service['offpeak_headway_min']
    graph={k:[] for k in stations}
    for line in city['lines']:
        pairs=list(zip(line['stations'],line['stations'][1:]))
        total=sum(distance_m(point(a),point(b)) for a,b in pairs)
        for a,b in pairs:
            minutes=line['end_to_end_min']*distance_m(point(a),point(b))/total
            graph[a].append((b,minutes,line['id']));graph[b].append((a,minutes,line['id']))
    choices=[]
    for walk_a,source in starts:
        for walk_b,target in ends:
            if source==target:continue
            q=[(0,source,'',[])];seen=set()
            while q:
                elapsed,k,line,path=heapq.heappop(q)
                if (k,line) in seen:continue
                seen.add((k,line))
                if k==target:
                    walk_min=(walk_a+walk_b)/75
                    travel=walk_min+5+wait+elapsed
                    # Do not promise trips whose station access/ride falls outside service hours.
                    board=local.hour*60+local.minute+walk_a/75+5
                    finish=board+wait+elapsed
                    if board>=service['start_hour']*60 and finish<=service['end_hour']*60:
                        choices.append((travel,source,target,path+[k],walk_a+walk_b))
                    break
                for neighbor,minutes,new_line in graph[k]:
                    transfer=(wait+5) if line and line!=new_line else 0
                    heapq.heappush(q,(elapsed+minutes+transfer,neighbor,new_line,path+[k]))
    if not choices:raise TransitUnavailable('No scheduled metro journey at this time. Choose another mode.')
    mins,a,b,path,walk= min(choices)
    pts=[origin]+[point(k) for k in path]+[dest]
    distance=int(walk+sum(distance_m(point(x),point(y)) for x,y in zip(path,path[1:])))
    return [RouteOption(0,f"Metro: {stations[a]['name']} to {stations[b]['name']}",distance,math.ceil(mins*60),math.ceil(mins*60),0,pts)]
