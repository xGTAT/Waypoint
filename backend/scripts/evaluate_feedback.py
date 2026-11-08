"""Deterministic synthetic hold-out evaluation, NOT a claim of real-world ETA accuracy.

Train only on earlier trips. Hidden true durations are used only for evaluation.
Bucket labels and departure times are the only inputs the widening function sees.
Run from backend: python scripts/evaluate_feedback.py
"""
import json,random,sys
from pathlib import Path
from datetime import datetime,timedelta,timezone
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from app.services.correction import allowance

def evaluate():
    rng=random.Random(48193)
    scenarios={'accurate_provider':(1.0,.08),'systematic_20pct_underestimate':(1.20,.06),'volatile_traffic':(1.15,.22),'late_departures_accurate_provider':(1,.08)}
    results={}
    for name,(bias,noise) in scenarios.items():
        train=[];test=[]
        for i in range(200):
            provider=1800
            actual=max(300,round(provider*rng.gauss(bias,noise)))
            start=datetime(2026,1,1,tzinfo=timezone.utc)+timedelta(days=i)
            leave=start-timedelta(seconds=provider+300)
            depart=leave+(timedelta(minutes=15) if name.startswith('late_departures') else timedelta())
            arrived=depart+timedelta(seconds=actual)
            delay=(arrived-start).total_seconds()
            outcome='on_time' if delay<=0 else 'late_5_10' if 300<=delay<=600 else 'late_15_plus' if delay>=900 else None
            observed={'provider_travel_s':provider,'event_start':start.isoformat(),'planned_leave_at':leave.isoformat(),'actual_departed_at':depart.isoformat(),'outcome':outcome}
            if i<140:train.append(observed)
            else:test.append((provider,actual))
        extra,eligible,_=allowance(1800,train)
        n=len(test)
        # Safety coverage is not point-estimate accuracy; widening can trade more lead time for coverage.
        results[name]={'training_trips':140,'eligible_bucket_trips':eligible,'held_out_trips':n,
          'provider_mae_seconds':round(sum(abs(a-p) for p,a in test)/n,1),
          'baseline_15pct_coverage':round(sum(a<=p+300 for p,a in test)/n,3),
          'feedback_heuristic_coverage':round(sum(a<=p+extra for p,a in test)/n,3),
          'allowance_seconds':extra}
    return {'evidence':'synthetic, fixed seed, 70/30 chronological split; no real trip accuracy established','limitations':['No numeric model trained from bucket taps.','Simulated distributions do not validate Indian traffic or provider quality.','True durations hidden from model and used only to score held-out coverage.','1-4 and 11-14 minutes late are deliberately unreported, not forced into false buckets.'], 'scenarios':results}
if __name__=='__main__':print(json.dumps(evaluate(),indent=2))
